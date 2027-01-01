package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Villagers in smoke head for the nearest way out. Ordinary doors they open by themselves (vanilla AI),
 * doors that cannot be opened by hand they break like zombies, only much slower.
 */
final class VillagerEscape {
    static final int PERIOD = 5;
    /** Ticks one villager needs to break an iron door (a zombie needs 240 for a wooden one). */
    /** Iron doors. */
    private static final int BREAK_TIME = 1800;
    /** Wooden doors: slowly, 45 seconds. */
    private static final int WOOD_TIME = 900;
    /** A blast door takes five minutes. */
    private static final int BLAST_TIME = 6000;
    private static final int GLASS_TIME = 100;

    private static final class Escape {
        ServerLevel level;
        AbstractVillager villager;
        Set<BlockPos> room;
        List<BlockPos> doors;
        List<BlockPos> openings;
        List<BlockPos> glass;
        BlockPos door;
        int calls;
        int until;
        int nextShout;
    }

    private static final class Damage {
        int ticks;
        long touched;
    }

    private static final Map<UUID, Escape> ESCAPES = new HashMap<>();
    /** Shared per door, so several villagers break it faster. */
    private static final Map<BlockPos, Damage> DOORS = new HashMap<>();

    private VillagerEscape() {
    }

    static void clear() {
        ESCAPES.clear();
        DOORS.clear();
    }

    /** Called once a second while the villager stands in smoke. */
    static void start(ServerLevel level, AbstractVillager villager, Set<BlockPos> room, List<BlockPos> doors,
                      List<BlockPos> openings, List<BlockPos> glass) {
        // A villager led on a lead goes where it is led.
        if (villager.isLeashed()) {
            return;
        }
        Escape escape = ESCAPES.computeIfAbsent(villager.getUUID(), id -> new Escape());
        escape.level = level;
        escape.villager = villager;
        escape.room = room;
        escape.doors = new ArrayList<>(doors);
        escape.openings = new ArrayList<>(openings);
        escape.glass = new ArrayList<>(glass);
        // Keeps running a few seconds longer, so they do not stop on the doorstep.
        escape.until = villager.tickCount + 80;
    }

    static void tick(ServerLevel level) {
        ESCAPES.values().removeIf(escape -> {
            if (escape.level != level) {
                return false;
            }
            if (!escape.villager.isAlive() || escape.villager.isRemoved() || escape.villager.isLeashed() || escape.villager.tickCount > escape.until) {
                return true;
            }
            run(level, escape);
            return false;
        });
    }

    private static void run(ServerLevel level, Escape escape) {
        AbstractVillager villager = escape.villager;
        if (villager.isSleeping()) {
            villager.stopSleeping();
        }
        BlockPos door = nearestDoor(level, escape);
        BlockPos target = null;
        // Glass is the quicker way out when there is no door, or only one that has to be broken down.
        BlockPos pane = escape.openings.isEmpty() && (door == null || locked(level.getBlockState(door)))
                ? nearestGlass(level, escape) : null;
        if (pane != null) {
            target = pane;
            if (villager.distanceToSqr(Vec3.atBottomCenterOf(pane)) < 3.5) {
                breakDown(level, escape, pane, GLASS_TIME, SoundEvents.GLASS_HIT);
            }
        } else if (door != null) {
            Direction out = outside(escape, door);
            BlockState state = level.getBlockState(door);
            if (locked(state)) {
                target = door.relative(out.getOpposite());
                if (villager.distanceToSqr(Vec3.atBottomCenterOf(door)) < 3.0) {
                    boolean blast = state.getBlock() instanceof BlastDoorBlock;
                    breakDown(level, escape, door, blast ? BLAST_TIME : state.getBlock() instanceof DoorBlock d && d.type().canOpenByHand()
                                    ? WOOD_TIME : BREAK_TIME,
                            SoundEvents.ZOMBIE_ATTACK_IRON_DOOR);
                }
            } else {
                target = door.relative(out, 4);
            }
        } else {
            double best = Double.MAX_VALUE;
            for (BlockPos opening : escape.openings) {
                double distance = villager.blockPosition().distSqr(opening);
                if (distance < best) {
                    best = distance;
                    target = opening;
                }
            }
        }
        if (target == null) {
            return;
        }
        if (villager instanceof Villager) {
            villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.75F, 0));
        } else {
            villager.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 0.75);
        }
    }

    /** The side of the door that leads out of the room, or null for a door inside the room or elsewhere. */
    private static Direction outside(Escape escape, BlockPos door) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (escape.room.contains(door.relative(side.getOpposite())) && !escape.room.contains(door.relative(side))) {
                return side;
            }
        }
        return null;
    }

    private static boolean locked(BlockState state) {
        if (state.getBlock() instanceof BlastDoorBlock) {
            return true;
        }
        return state.getBlock() instanceof DoorBlock && !state.getValue(DoorBlock.OPEN);
    }

    private static boolean doorway(BlockState state) {
        if (state.getBlock() instanceof BlastDoorBlock door) {
            return !state.getValue(BlastDoorBlock.OPEN) && state.getValue(BlastDoorBlock.PART) < door.width;
        }
        return state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER;
    }

    private static BlockPos nearestDoor(ServerLevel level, Escape escape) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos pos : escape.doors) {
            if (!doorway(level.getBlockState(pos)) || outside(escape, pos) == null) {
                continue;
            }
            double distance = escape.villager.blockPosition().distSqr(pos);
            if (distance < best) {
                best = distance;
                nearest = pos;
            }
        }
        return nearest;
    }

    private static BlockPos nearestGlass(ServerLevel level, Escape escape) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos pos : escape.glass) {
            double distance = escape.villager.blockPosition().distSqr(pos);
            // Only panes at the height of the villager's body.
            if (distance < best && Math.abs(pos.getY() - escape.villager.getBlockY()) <= 1
                    && SmokeSystem.glass(level.getBlockState(pos))
                    && SmokeSystem.glass(level.getBlockState(pos.above()))) {
                best = distance;
                nearest = pos;
            }
        }
        return nearest;
    }

    private static void breakDown(ServerLevel level, Escape escape, BlockPos pos, int time, SoundEvent hit) {
        AbstractVillager villager = escape.villager;
        if (!ForgeEventFactory.getMobGriefingEvent(level, villager)) {
            return;
        }
        long now = level.getGameTime();
        Damage damage = DOORS.computeIfAbsent(pos, key -> new Damage());
        // It recovers if nobody has hit it for a while.
        if (now - damage.touched > 100) {
            damage.ticks = 0;
        }
        damage.touched = now;
        damage.ticks += PERIOD;
        villager.getLookControl().setLookAt(Vec3.atCenterOf(pos.above()));
        if (escape.calls++ % 4 == 0) {
            villager.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, pos, hit, SoundSource.NEUTRAL, 0.7F, 0.9F + level.random.nextFloat() * 0.2F);
        }
        if (villager.tickCount >= escape.nextShout) {
            level.playSound(null, villager.getX(), villager.getEyeY(), villager.getZ(),
                    IndustrialMod.VILLAGER_DOOR_SOUND.get(), SoundSource.NEUTRAL, 1.4F, 1.0F);
            escape.nextShout = villager.tickCount + 120;
        }
        level.destroyBlockProgress(villager.getId(), pos, Math.min(9, damage.ticks * 10 / time));
        if (damage.ticks >= time) {
            level.destroyBlockProgress(villager.getId(), pos, -1);
            boolean pane = SmokeSystem.glass(level.getBlockState(pos));
            level.destroyBlock(pos, true, villager);
            if (pane) {
                level.destroyBlock(pos.above(), true, villager);
            }
            DOORS.remove(pos);
        }
    }
}
