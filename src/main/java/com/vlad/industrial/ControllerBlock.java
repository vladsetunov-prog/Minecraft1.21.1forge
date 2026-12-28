package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

public class ControllerBlock extends Block implements WorldlyContainerHolder {
    public ControllerBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT);
    }

    @Override
    public WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        BlockPos chimney = pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()).above();
        return level.getBlockEntity(chimney) instanceof FurnaceBlockEntity furnace
                ? new FurnaceSide(furnace, true) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos chimney = pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite()).above();
        if (!level.isClientSide && level.getBlockEntity(chimney) instanceof FurnaceBlockEntity furnace) {
            player.openMenu(furnace);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
