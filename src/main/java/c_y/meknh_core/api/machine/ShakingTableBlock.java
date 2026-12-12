package c_y.meknh_core.api.machine;

import c_y.meknh_core.common.data.voltage.MachineLevel;
import c_y.meknh_core.common.security.SecurityInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jetbrains.annotations.Nullable;

/** The discharge end owns the machine. Its feed extension has no item, ticker or block entity. */
public final class ShakingTableBlock extends MachineBlock {
    // Old saves have no second block. Keep their footprint until the player places the machine again.
    public static final BooleanProperty EXTENDED = BooleanProperty.create("extended");
    private static final VoxelShape FRONT_SHAPE = box(0, 0, 0, 16, 12, 16);
    private static final VoxelShape FEED_SHAPE = box(0, 0, 0, 16, 15, 16);
    final Feed feed;

    ShakingTableBlock(Properties properties, MachineDefinition definition, MachineLevel level) {
        super(properties.noOcclusion().pushReaction(PushReaction.BLOCK), definition, level);
        registerDefaultState(defaultBlockState().setValue(EXTENDED, false));
        feed = new Feed(this);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(EXTENDED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(EXTENDED) ? FRONT_SHAPE : FEED_SHAPE;
    }

    public static BlockPos feedPos(BlockState state, BlockPos pos) {
        return pos.relative(state.getValue(FACING).getOpposite());
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        Direction forward = context.getHorizontalDirection();
        BlockPos other = context.getClickedPos().relative(forward);
        if (!level.getWorldBorder().isWithinBounds(other) || !level.hasChunkAt(other)) return null;
        var placement = BlockPlaceContext.at(context, other, context.getClickedFace());
        Player player = context.getPlayer();
        if (player != null && (!level.mayInteract(player, other)
                || !player.mayUseItemAt(other, context.getClickedFace(), context.getItemInHand()))) return null;
        var collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        if (!level.getBlockState(other).canBeReplaced(placement)
                || !level.isUnobstructed(feed.defaultBlockState(), other, collision)) return null;
        return defaultBlockState().setValue(FACING, forward.getOpposite()).setValue(EXTENDED, true);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            level.setBlockAndUpdate(feedPos(state, pos), feed.defaultBlockState().setValue(FACING, state.getValue(FACING)));
        }
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                       boolean harvest, FluidState fluid) {
        return SecurityInteractions.checkAccess(level, pos, player)
                && super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!level.isClientSide && !next.is(this)) {
            if (level.getBlockEntity(pos) instanceof MachineBlockEntity machine) {
                var inventory = machine.inventory();
                for (int slot = 0; slot < inventory.getSlots(); slot++) {
                    popResource(level, pos, inventory.getStackInSlot(slot));
                }
            }
            if (state.getValue(EXTENDED)) {
                BlockPos back = feedPos(state, pos);
                BlockState other = level.getBlockState(back);
                if (other.is(feed) && other.getValue(FACING) == state.getValue(FACING)) {
                    level.removeBlock(back, false);
                }
            }
        }
        super.onRemove(state, level, pos, next, moved);
    }

    public static final class Feed extends Block {
        private final ShakingTableBlock table;

        private Feed(ShakingTableBlock table) {
            super(Properties.of().strength(3.5F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops()
                    .noOcclusion().pushReaction(PushReaction.BLOCK).dropsLike(table));
            this.table = table;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return FEED_SHAPE;
        }

        @Override
        public MutableComponent getName() {
            return table.getName();
        }

        @Override
        public ItemStack getCloneItemStack(BlockState state, HitResult hit, LevelReader level, BlockPos pos, Player player) {
            return new ItemStack(table);
        }

        public @Nullable BlockPos mainPos(BlockGetter level, BlockPos pos, BlockState state) {
            Direction facing = state.getValue(FACING);
            BlockPos main = pos.relative(facing);
            return matches(level.getBlockState(main), facing) ? main : null;
        }

        private boolean matches(BlockState front, Direction facing) {
            return front.is(table) && front.getValue(EXTENDED) && front.getValue(FACING) == facing;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            BlockPos main = mainPos(level, pos, state);
            return main == null ? InteractionResult.PASS
                    : table.useWithoutItem(level.getBlockState(main), level, main, player, hit.withPosition(main));
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                   Player player, InteractionHand hand, BlockHitResult hit) {
            BlockPos main = mainPos(level, pos, state);
            return main == null ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                    : table.useItemOn(stack, level.getBlockState(main), level, main, player, hand, hit.withPosition(main));
        }

        @Override
        protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
            BlockPos main = mainPos(level, pos, state);
            return main == null ? super.getDestroyProgress(state, player, level, pos)
                    : level.getBlockState(main).getDestroyProgress(player, level, main);
        }

        @Override
        public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                           boolean harvest, FluidState fluid) {
            BlockPos main = mainPos(level, pos, state);
            return (main == null || SecurityInteractions.checkAccess(level, main, player))
                    && super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean moved) {
            super.onPlace(state, level, pos, previous, moved);
            if (!previous.is(this)) level.invalidateCapabilities(pos);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
            if (!next.is(this)) level.invalidateCapabilities(pos);
            if (!level.isClientSide && !next.is(this)) {
                BlockPos main = mainPos(level, pos, state);
                if (main != null) level.removeBlock(main, false);
            }
            super.onRemove(state, level, pos, next, moved);
        }

        void registerPorts(RegisterCapabilitiesEvent event) {
            forward(event, Capabilities.ItemHandler.BLOCK);
            forward(event, Capabilities.FluidHandler.BLOCK);
            forward(event, mekanism.common.capabilities.Capabilities.CHEMICAL.block());
        }

        private <T> void forward(RegisterCapabilitiesEvent event, BlockCapability<T, @Nullable Direction> capability) {
            event.registerBlock(capability, (level, pos, state, entity, side) -> {
                Direction facing = state.getValue(FACING);
                if (side == facing) return null;
                BlockPos main = pos.relative(facing);
                if (!level.hasChunkAt(main) || !matches(level.getBlockState(main), facing)) return null;
                return level.getCapability(capability, main, side);
            }, this);
        }
    }
}
