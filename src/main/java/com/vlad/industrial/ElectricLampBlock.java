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
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWERED, false));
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
