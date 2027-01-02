package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import java.util.ArrayList;
import java.util.List;

/**
 * A hatch in a wall for item pipes: a pipe on one side reaches the containers on every other side. It holds
 * nothing itself, so nothing can get stuck or lost in it. Can look like another block.
 */
public class ItemPortBlock extends Block implements EntityBlock {
    public ItemPortBlock(Properties properties) {
        super(properties);
    }

    /** The containers reached through the block at pos by a pipe on the given side of it. */
    static List<Container> containers(Level level, BlockPos pos, Direction pipeSide) {
        List<Container> found = new ArrayList<>(1);
        if (level.getBlockState(pos).getBlock() instanceof ItemPortBlock) {
            for (Direction side : Direction.values()) {
                BlockPos behind = pos.relative(side);
                if (side != pipeSide && level.isLoaded(behind)
                        && !(level.getBlockState(behind).getBlock() instanceof ItemPipeBlock)) {
                    Container container = HopperBlockEntity.getContainerAt(level, behind);
                    if (container != null) {
                        found.add(container);
                    }
                }
            }
        } else {
            Container container = HopperBlockEntity.getContainerAt(level, pos);
            if (container != null) {
                found.add(container);
            }
        }
        return found;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CamoBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return CamoExhaustBlock.disguise(stack, level, pos, player, hand, hit);
    }
}
