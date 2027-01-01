package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Walks cables and energy ports from a generator to the machines that take power. */
public final class PowerNetwork {
    public record Receiver(BlockPos pos, Direction side) {
    }

    private PowerNetwork() {
    }

    public static List<Receiver> find(Level level, Set<BlockPos> own) {
        List<Receiver> found = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>(own);
        for (BlockPos part : own) {
            for (Direction out : Direction.values()) {
                BlockPos next = part.relative(out);
                if (!own.contains(next) && level.isLoaded(next) && !CutData.isCut(level, part, out)) {
                    visit(level, next, out, seen, queue, found);
                }
            }
        }
        while (!queue.isEmpty() && seen.size() <= 256) {
            BlockPos node = queue.poll();
            BlockState here = level.getBlockState(node);
            for (Direction direction : Direction.values()) {
                BlockPos next = node.relative(direction);
                if (level.isLoaded(next) && (!(here.getBlock() instanceof PowerWire wire) || wire.joins(here, direction))) {
                    visit(level, next, direction, seen, queue, found);
                }
            }
            if (here.getBlock() instanceof FlatCableBlock flat) {
                for (BlockPos corner : flat.corners(level, node, here)) {
                    if (level.isLoaded(corner) && seen.add(corner)) {
                        queue.add(corner);
                    }
                }
            }
        }
        // Lamps and detectors need very little, so they are served first.
        found.sort(Comparator.comparing(r -> !(level.getBlockState(r.pos()).getBlock() instanceof DeviceBlock)));
        return found;
    }

    private static void visit(Level level, BlockPos next, Direction from, Set<BlockPos> seen,
                              ArrayDeque<BlockPos> queue, List<Receiver> found) {
        BlockState state = level.getBlockState(next);
        if (state.getBlock() instanceof PowerWire) {
            if (!CutData.isCut(level, next, from.getOpposite()) && seen.add(next)) {
                queue.add(next);
            }
        } else if (seen.add(next)) {
            found.add(new Receiver(next, from.getOpposite()));
            if (state.getBlock() instanceof ElectricPortBlock) {
                queue.add(next);
            }
        }
    }

    /** Hands out at most this much energy and returns how much was taken. */
    public static int push(Level level, List<Receiver> receivers, int budget) {
        int left = budget;
        for (Receiver receiver : receivers) {
            if (left <= 0) {
                break;
            }
            if (!level.isLoaded(receiver.pos())) {
                continue;
            }
            BlockEntity entity = level.getBlockEntity(receiver.pos());
            if (entity == null) {
                continue;
            }
            IEnergyStorage storage = entity.getCapability(ForgeCapabilities.ENERGY, receiver.side()).orElse(null);
            if (storage != null && storage.canReceive()) {
                left -= storage.receiveEnergy(left, false);
            }
        }
        return budget - left;
    }
}
