package com.vlad.industrial;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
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
public class CableBlock extends LinkedBlock implements PowerWire {
    public CableBlock(Properties properties, double radius) {
        super(properties, radius);
    }

    @Override
    protected Link linkTo(LevelAccessor level, BlockPos neighbour, BlockState state) {
        return link(level, neighbour, state);
    }

    @Override
    public boolean joins(BlockState state, Direction side) {
        return state.getValue(LINKS.get(side)) != Link.NONE;
    }

    static Link link(LevelAccessor level, BlockPos neighbour, BlockState state) {
        if (state.getBlock() instanceof PowerWire) {
            return Link.PIPE;
        }
        if (state.getBlock() instanceof ElectricPortBlock || state.getBlock() instanceof WindmillBlock) {
            return Link.MACHINE;
        }
        // A lamp hangs on a port; a cable does not plug into its glass.
        if (state.getBlock() instanceof ElectricLampBlock) {
            return Link.NONE;
        }
        if (ExhaustPipeBlock.isFurnace(level, neighbour, state)) {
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
    protected boolean isRandomlyTicking(BlockState state) {
        return true;
    }

    @Override
    protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
                              net.minecraft.util.RandomSource random) {
        BlockState updated = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(state, level, pos);
        if (updated != state && updated.is(this)) {
            level.setBlock(pos, updated, 3);
        }
    }

    /** Only a brush changes the texture. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return Brushing.restyle(stack, state, STYLE, level, pos, player, hand);
    }
}
