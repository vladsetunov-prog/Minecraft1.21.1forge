package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** Power cable. The generator walks the network itself, so cables need no block entity. */
public class CableBlock extends LinkedBlock {
    public CableBlock(Properties properties, double radius) {
        super(properties, radius);
    }

    @Override
    protected Link linkTo(LevelAccessor level, BlockPos neighbour, BlockState state) {
        if (state.getBlock() instanceof CableBlock) {
            return Link.PIPE;
        }
        if (ExhaustPipeBlock.isFurnace(state)) {
            return Link.MACHINE;
        }
        var entity = level.getBlockEntity(neighbour);
        if (entity != null) {
            for (Direction side : Direction.values()) {
                if (entity.getCapability(ForgeCapabilities.ENERGY, side).isPresent()) {
                    return Link.MACHINE;
                }
            }
        }
        return Link.NONE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            level.setBlock(pos, state.cycle(STYLE), 2);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
