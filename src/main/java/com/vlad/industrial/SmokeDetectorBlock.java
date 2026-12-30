package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Button sized sensor. Needs a little power; beeps while there is smoke in its room. */
public class SmokeDetectorBlock extends DeviceBlock {
    public static final BooleanProperty ALARM = BooleanProperty.create("alarm");

    public SmokeDetectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(POWERED, false)
                .setValue(ALARM, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ALARM);
    }

    @Override
    int cost() {
        return 1;
    }

    /** A cable may come from any side. */
    @Override
    boolean acceptsPower(BlockState state, Direction side) {
        return true;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return turned(state.getValue(FACING), 3, 2);
    }
}
