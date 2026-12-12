package c_y.meknh_core.common.bloomery;

import c_y.meknh_core.api.multiblock.MultiblockControllerBlock;
import c_y.meknh_core.common.blast.PrimitiveBlastFurnaceRegistration;
import c_y.meknh_core.common.security.SecurityInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 炉口是独立的结构件，所有操作都交给正下方同一座炉。 */
public final class BloomeryTopBlock extends Block {
    private static final VoxelShape SHAPE = Shapes.join(Shapes.block(), box(4, 7, 4, 12, 16, 12), BooleanOp.ONLY_FIRST);

    BloomeryTopBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(MultiblockControllerBlock.FORMED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MultiblockControllerBlock.FORMED);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable static BloomeryBlockEntity controller(Level world, BlockPos top) {
        return world.getBlockEntity(top.below(2)) instanceof BloomeryBlockEntity furnace ? furnace : null;
    }

    /** 仅已组装的中、上段跟随炉座权限。普通耐火砖不参与。 */
    @Nullable public static BloomeryBlockEntity owner(Level world, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof MultiblockControllerBlock)
            return world.getBlockEntity(pos) instanceof BloomeryBlockEntity furnace ? furnace : null;
        BlockPos base;
        if (state.getBlock() instanceof BloomeryTopBlock) base = pos.below(2);
        else if (state.is(PrimitiveBlastFurnaceRegistration.PRIMITIVE_BLAST_FURNACE_BRICKS.get())) base = pos.below();
        else return null;
        return world.getBlockEntity(base) instanceof BloomeryBlockEntity furnace && furnace.intact() ? furnace : null;
    }

    @Override protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, world, pos, old, moved);
        if (!world.isClientSide && !state.is(old.getBlock())) {
            var furnace = controller(world, pos);
            if (state.getValue(MultiblockControllerBlock.FORMED) && (furnace == null || !furnace.intact()))
                world.setBlock(pos, defaultBlockState(), Block.UPDATE_CLIENTS);
            if (furnace != null) furnace.invalidateStructure();
        }
    }

    @Override protected void onRemove(BlockState state, Level world, BlockPos pos, BlockState next, boolean moved) {
        if (!world.isClientSide && !state.is(next.getBlock())) {
            var furnace = controller(world, pos);
            if (furnace != null) furnace.invalidateStructure();
        }
        super.onRemove(state, world, pos, next, moved);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level world, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        if (held.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int slot = BloomeryBlockEntity.accepts(0, held) ? 0 : 1;
        if (!BloomeryBlockEntity.accepts(slot, held)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (world.isClientSide) return ItemInteractionResult.SUCCESS;
        var furnace = controller(world, pos);
        if (furnace == null || !furnace.intact() || !SecurityInteractions.checkAccess(world, furnace.getBlockPos(), player))
            return ItemInteractionResult.FAIL;
        ItemStack rest = furnace.ownItems().insertItem(slot, held.copy(), false);
        if (!player.getAbilities().instabuild) player.setItemInHand(hand, rest);
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player,
                                                          BlockHitResult hit) {
        if (world.isClientSide) return InteractionResult.SUCCESS;
        var furnace = controller(world, pos);
        if (furnace == null || !furnace.intact()) return InteractionResult.PASS;
        if (SecurityInteractions.tryCycle(world, furnace.getBlockPos(), player)) return InteractionResult.CONSUME;
        if (!SecurityInteractions.checkAccess(world, furnace.getBlockPos(), player)) return InteractionResult.FAIL;
        if (player instanceof ServerPlayer serverPlayer) furnace.openControllerGui(serverPlayer);
        return InteractionResult.CONSUME;
    }
}
