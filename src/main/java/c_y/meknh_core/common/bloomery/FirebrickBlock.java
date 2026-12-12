package c_y.meknh_core.common.bloomery;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 同一块耐火砖只在成型的块炼炉内显示红砖铁箍外壳。 */
public final class FirebrickBlock extends Block {
    public static final BooleanProperty BLOOMERY = BooleanProperty.create("bloomery");

    public FirebrickBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BLOOMERY, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BLOOMERY);
    }

    @Override protected void onPlace(BlockState state, Level world, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, world, pos, old, moved);
        // 活塞会把原方块状态一起搬走。外壳只属于原炉体。
        if (!world.isClientSide && state.getValue(BLOOMERY) && !old.is(this)
                && BloomeryTopBlock.owner(world, pos, state) == null)
            world.setBlock(pos, defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
