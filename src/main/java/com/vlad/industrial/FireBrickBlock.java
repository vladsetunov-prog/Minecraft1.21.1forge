package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class FireBrickBlock extends Block implements WorldlyContainerHolder {
    public FireBrickBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        if (!level.isClientSide && !oldState.is(this)) {
            FurnaceStructure.tryForm(level, pos);
            FurnaceStructure.refreshAround(level, pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this)) {
            FurnaceStructure.refreshAround(level, pos);
        }
    }

    /** The bottom centre brick of a built furnace lets a hopper underneath take the result. */
    @Override
    public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        if (level.getBlockState(pos.above()).isAir()
                && level.getBlockEntity(pos.above(2)) instanceof FurnaceBlockEntity furnace) {
            return new FurnaceSide(furnace, false);
        }
        return null;
    }
}
