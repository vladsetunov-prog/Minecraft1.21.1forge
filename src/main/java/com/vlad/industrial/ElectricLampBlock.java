package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Caged lamp: stands on, hangs from or sticks out of an electric port. */
public class ElectricLampBlock extends DeviceBlock {
    public ElectricLampBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWERED, false)
                .setValue(MOUNTED, false));
    }

    /** Standing on an energy port: drawn with a sealed collar, so that the two look like one fitting. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty MOUNTED =
            net.minecraft.world.level.block.state.properties.BooleanProperty.create("mounted");

    @Override
    protected void createBlockStateDefinition(
            net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,
                    BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(MOUNTED);
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        if (state == null) {
            return null;
        }
        BlockPos support = context.getClickedPos().relative(state.getValue(FACING).getOpposite());
        return state.setValue(MOUNTED,
                context.getLevel().getBlockState(support).getBlock() instanceof ElectricPortBlock);
    }

    @Override
    int cost() {
        return 2;
    }

    @Override
    boolean acceptsPower(BlockState state, Direction side) {
        return side == state.getValue(FACING).getOpposite();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return turned(state.getValue(FACING), 4, 13);
    }
}
