package com.vlad.industrial;

import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * Item pipe. A pipe in extract mode pulls from the inventories it touches and delivers through the network
 * into inventories that touch ordinary pipes, nearest first. Items move directly, nothing is stored inside.
 */
public class ItemPipeBlock extends LinkedBlock {
    public static final BooleanProperty EXTRACT = BooleanProperty.create("extract");
    private static final int PERIOD = 10;
    private static final int MAX_PIPES = 256;

    private final int throughput;

    public ItemPipeBlock(Properties properties, double radius, int throughput) {
        super(properties, radius);
        this.throughput = throughput;
        registerDefaultState(stateDefinition.any().setValue(EXTRACT, false).setValue(STYLE, 0)
                .setValue(LINKS.get(Direction.NORTH), Link.NONE).setValue(LINKS.get(Direction.SOUTH), Link.NONE)
                .setValue(LINKS.get(Direction.EAST), Link.NONE).setValue(LINKS.get(Direction.WEST), Link.NONE)
                .setValue(LINKS.get(Direction.UP), Link.NONE).setValue(LINKS.get(Direction.DOWN), Link.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(EXTRACT);
    }

    @Override
    protected Link linkTo(LevelAccessor level, BlockPos neighbour, BlockState state) {
        if (state.getBlock() instanceof ItemPipeBlock) {
            return Link.PIPE;
        }
        return state.getBlock() instanceof ItemPortBlock || state.getBlock() instanceof WorldlyContainerHolder || level.getBlockEntity(neighbour) instanceof Container
                ? Link.MACHINE : Link.NONE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            BlockState next = state.cycle(EXTRACT);
            level.setBlock(pos, next, 2);
            level.scheduleTick(pos, this, PERIOD);
            player.displayClientMessage(Component.translatable(next.getValue(EXTRACT)
                    ? "message.industrial.pipe_extract" : "message.industrial.pipe_insert"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** Only a brush changes the texture. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        return Brushing.restyle(stack, state, STYLE, level, pos, player, hand);
    }

    private record Target(Container container, Direction face) {
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(EXTRACT)) {
            return;
        }
        level.scheduleTick(pos, this, PERIOD);

        List<Target> targets = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        int budget = throughput;
        queue.add(pos);
        seen.add(pos);
        while (!queue.isEmpty()) {
            BlockPos current = queue.poll();
            BlockState here = level.getBlockState(current);
            if (!(here.getBlock() instanceof ItemPipeBlock pipe)) {
                continue;
            }
            budget = Math.min(budget, pipe.throughput);
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction);
                Link link = here.getValue(LINKS.get(direction));
                if (link == Link.NONE || !level.isLoaded(next)) {
                    continue;
                }
                if (link == Link.PIPE) {
                    if (seen.size() < MAX_PIPES && seen.add(next)) {
                        queue.add(next);
                    }
                } else if (!here.getValue(EXTRACT)) {
                    for (Container container : ItemPortBlock.containers(level, next, direction.getOpposite())) {
                        targets.add(new Target(container, direction.getOpposite()));
                    }
                }
            }
        }

        for (Direction direction : Direction.values()) {
            if (state.getValue(LINKS.get(direction)) != Link.MACHINE || targets.isEmpty()) {
                continue;
            }
            for (Container source : ItemPortBlock.containers(level, pos.relative(direction), direction.getOpposite())) {
                budget -= move(source, direction.getOpposite(), targets, budget);
            }
        }
    }

    private static int move(Container source, Direction face, List<Target> targets, int budget) {
        int[] slots = source instanceof WorldlyContainer sided
                ? sided.getSlotsForFace(face) : IntStream.range(0, source.getContainerSize()).toArray();
        int total = 0;
        for (int slot : slots) {
            for (Target target : targets) {
                ItemStack stack = source.getItem(slot);
                // A port can lead back into the container the items come from.
                if (target.container() == source) {
                    continue;
                }
                if (total >= budget || stack.isEmpty()) {
                    break;
                }
                if (!source.canTakeItem(target.container(), slot, stack)
                        || source instanceof WorldlyContainer sided && !sided.canTakeItemThroughFace(slot, stack, face)) {
                    break;
                }
                int amount = Math.min(budget - total, stack.getCount());
                ItemStack rest = HopperBlockEntity.addItem(null, target.container(), stack.copyWithCount(amount),
                        target.face());
                int moved = amount - rest.getCount();
                if (moved > 0) {
                    source.removeItem(slot, moved);
                    source.setChanged();
                    total += moved;
                }
            }
        }
        return total;
    }
}
