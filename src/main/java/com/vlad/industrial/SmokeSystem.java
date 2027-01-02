package com.vlad.industrial;

import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.core.SectionPos;
import com.vlad.industrial.stirling.StirlingBlock;
import com.vlad.industrial.stirling.StirlingBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.AbstractCandleBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Smoke in closed rooms. Rooms are cached with their walls. Each tick a limited number of cached blocks is
 * re-checked and a limited number of blocks is flood-filled; a long fill continues on the next tick.
 * Once a second: add smoke from working furnaces and engines, vent open rooms, leave soot, apply the effects.
 * Room smoke is not saved with the world; soot is (SootData).
 */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID)
public final class SmokeSystem {
    private static final int MAX_ROOM = 3000;
    private static final int FLOOD_BUDGET = 500;
    private static final int CHECK_BUDGET = 600;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "smoke"));

    private static final ResourceKey<DamageType> AIR_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "no_air"));
    /** Share of the smoke lost per second through each open block (a door is two blocks). */
    private static final double LEAK_PER_OPENING = 0.015;
    /** Torches alone never raise smoke above this level: visible and unpleasant, but not deadly. */
    private static final double TORCH_LIMIT = 15;
    private static final double SLEEP_DEATH_DENSITY = 30;
    private static final ResourceKey<DamageType> SLEEP_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "smoke_sleep"));

    private static final class Room {
        final Set<BlockPos> cells;
        final Set<BlockPos> walls;
        /** Walls and then cells, re-checked in a rolling window. */
        final List<BlockPos> watch = new ArrayList<>();
        final List<BlockPos> doors = new ArrayList<>();
        final List<BlockPos> openings = new ArrayList<>();
        AABB bounds;
        double density;
        /** Oxygen, 0..100 percent. */
        double air = 100;
        /** Coal dust, 0..100. */
        double dust;
        /** No oxygen: starts below 5 percent and ends at 10, so flames do not flicker. */
        boolean dead;
        final List<BlockPos> vents = new ArrayList<>();
        /** Lower halves of two block tall glass, for villagers. */
        final List<BlockPos> glass = new ArrayList<>();
        int cursor;
        /** Last second a villager was inside. */
        int seen = -10;
        boolean dirty;
        boolean leaking;

        Room(Set<BlockPos> cells, Set<BlockPos> walls) {
            this.cells = cells;
            this.walls = walls;
        }
    }

    /** A flood fill in progress. */
    private static final class Fill {
        final BlockPos start;
        final Set<BlockPos> cells = new HashSet<>();
        final Set<BlockPos> walls = new HashSet<>();
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();

        Fill(BlockPos start) {
            this.start = start;
            cells.add(start);
            queue.add(start);
        }
    }

    private static final class World {
        final List<Room> rooms = new ArrayList<>();
        final LinkedHashSet<BlockPos> requests = new LinkedHashSet<>();
        /** Smoke waiting for its room to be filled. */
        final Map<BlockPos, Double> pending = new HashMap<>();
        Fill fill;
        boolean anyDead;
        /** Oxygen of rooms from before the last restart, by one of their cells. */
        Map<BlockPos, Double> saved;
        /** Cells recently found to be open to the sky: torches there are not checked again for a while. */
        final Map<BlockPos, Integer> open = new HashMap<>();
    }

    private static final class Lungs {
        double exposure;
        int nextCough;
        int seen;
        int nextScream;
    }

    private static final Map<ServerLevel, World> WORLDS = new HashMap<>();
    private static final Map<UUID, Lungs> LUNGS = new HashMap<>();

    private static int ticks;
    private static int seconds;

    private SmokeSystem() {
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        WORLDS.clear();
        VillagerEscape.clear();
        LUNGS.clear();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        boolean second = ++ticks % 20 == 0;
        if (second) {
            seconds++;
        }
        for (ServerLevel level : event.getServer().getAllLevels()) {
            World world = WORLDS.computeIfAbsent(level, key -> new World());
            if (level.players().isEmpty()) {
                continue;
            }
            verify(level, world);
            fill(level, world);
            if (ticks % 10 == 0) {
                for (ServerPlayer player : level.players()) {
                    report(world, player);
                }
            }
            if (ticks % VillagerEscape.PERIOD == 0) {
                VillagerEscape.tick(level);
            }
            if (second) {
                world.open.values().removeIf(until -> until < seconds);
                if (world.saved == null) {
                    world.saved = AirData.get(level).load();
                }
                seed(level, world);
                villagers(level, world);
                sources(level, world);
                flames(level, world);
                for (Room room : new ArrayList<>(world.rooms)) {
                    vent(level, world, room);
                    showSmoke(level, room);
                    soot(level, room);
                    mobs(level, room);
                }
                for (ServerPlayer player : level.players()) {
                    breathe(level, player, world);
                }
                Map<BlockPos, Double> store = new HashMap<>(world.saved);
                world.anyDead = false;
                for (Room room : world.rooms) {
                    room.dead = !room.leaking && room.air < (room.dead ? 10 : 5);
                    world.anyDead |= room.dead;
                    if (room.air < 99 && !room.leaking && !room.cells.isEmpty()) {
                        store.put(room.cells.iterator().next(), room.air);
                    }
                }
                AirData.get(level).store(store);
            }
        }
        if (second) {
            // Lungs of entities that are out of smoke recover and are then forgotten.
            LUNGS.values().removeIf(lungs -> {
                if (lungs.seen == seconds) {
                    return false;
                }
                lungs.exposure -= 5;
                return lungs.exposure <= 0;
            });
        }
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock) {
            return state.getValue(BlockStateProperties.OPEN);
        }
        // Its collision is thinner than a block, but a shut blast door is airtight.
        if (state.getBlock() instanceof BlastDoorBlock) {
            return state.getValue(BlastDoorBlock.OPEN);
        }
        if (state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock
                || state.getBlock() instanceof IronBarsBlock && !state.is(Blocks.IRON_BARS)) {
            return false;
        }
        return !state.isCollisionShapeFullBlock(level, pos);
    }

    private static boolean door(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof BlastDoorBlock;
    }

    private static void check(ServerLevel level, Room room, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return;
        }
        boolean open = passable(level, pos);
        if (room.walls.contains(pos) && open) {
            // Reported once: a leaking room must not be filled again and again.
            if (!room.openings.contains(pos)) {
                room.openings.add(pos);
                room.dirty = true;
            }
        } else if (!open && room.cells.remove(pos)) {
            room.dirty = true;
        }
    }

    private static void verify(ServerLevel level, World world) {
        if (world.rooms.isEmpty()) {
            return;
        }
        int share = Math.max(1, CHECK_BUDGET / world.rooms.size());
        for (Room room : world.rooms) {
            if (ticks % 5 == 0) {
                for (BlockPos pos : room.doors) {
                    check(level, room, pos);
                }
            }
            for (int i = 0; i < Math.min(share, room.watch.size()); i++) {
                check(level, room, room.watch.get(room.cursor++ % room.watch.size()));
            }
            // A closed opening makes the room worth filling again.
            if (room.openings.removeIf(pos -> level.isLoaded(pos) && !passable(level, pos))) {
                room.dirty = true;
            }
            if (room.dirty) {
                BlockPos start = null;
                for (BlockPos cell : room.cells) {
                    if (level.isLoaded(cell) && passable(level, cell)) {
                        start = cell;
                        break;
                    }
                }
                if (start != null) {
                    world.requests.add(start);
                    room.dirty = false;
                }
            }
        }
    }

    /** A closed room if there is one, otherwise a leaking room: smoke keeps gathering behind an open door. */
    private static Room roomAt(World world, BlockPos pos) {
        Room leaking = null;
        for (Room room : world.rooms) {
            if (room.cells.contains(pos)) {
                if (!room.leaking) {
                    return room;
                }
                leaking = room;
            }
        }
        return leaking;
    }

    /** Called when coal is broken: the dust hangs in the room around that block. */
    static void addDust(ServerLevel level, BlockPos pos, double amount) {
        World world = WORLDS.get(level);
        if (world == null) {
            return;
        }
        for (Direction side : Direction.values()) {
            Room room = roomAt(world, pos.relative(side));
            if (room != null) {
                room.dust = Math.min(100, room.dust + amount * 40 / Math.max(40, room.cells.size()));
                return;
            }
        }
    }

    /** What the gas detector and the fog on the screen need to know. */
    private static void report(World world, ServerPlayer player) {
        Room room = roomAt(world, BlockPos.containing(player.getEyePosition()));
        int air = room == null || room.leaking ? 100 : (int) Math.ceil(room.air);
        int smoke = room == null ? 0 : (int) Math.ceil(room.density);
        int dust = room == null ? 0 : (int) Math.ceil(room.dust);
        Net.CHANNEL.send(new GasPacket(air, smoke, dust), PacketDistributor.PLAYER.with(player));
    }

    /** Villagers breathe too, and their rooms are tracked even when no player is inside. */
    private static void villagers(ServerLevel level, World world) {
        Set<AbstractVillager> near = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            near.addAll(level.getEntitiesOfClass(AbstractVillager.class, player.getBoundingBox().inflate(32, 12, 32),
                    LivingEntity::isAlive));
        }
        for (AbstractVillager villager : near) {
            BlockPos head = BlockPos.containing(villager.getEyePosition());
            Room room = roomAt(world, head);
            if (room != null) {
                if (!room.leaking) {
                    consume(room, 6);
                }
                room.seen = seconds;
            } else if (world.fill == null && world.requests.isEmpty() && !world.open.containsKey(head)
                    && passable(level, head)
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ()) > head.getY()) {
                world.requests.add(head);
            }
        }
    }

    /** Smoke level (0..100) of the air at this position. */
    public static double densityAt(ServerLevel level, BlockPos pos) {
        World world = WORLDS.get(level);
        return world == null ? 0 : world.rooms.stream().filter(r -> r.cells.contains(pos))
                .mapToDouble(r -> r.density).max().orElse(0);
    }

    /** Every player under a roof gets their room tracked, for the oxygen. */
    private static void seed(ServerLevel level, World world) {
        for (ServerPlayer player : level.players()) {
            BlockPos head = BlockPos.containing(player.getEyePosition());
            if (!player.isSpectator() && world.fill == null && world.requests.isEmpty() && roomAt(world, head) == null
                    && !world.open.containsKey(head) && passable(level, head)
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, head.getX(), head.getZ()) > head.getY()) {
                world.requests.add(head);
            }
        }
    }

    /** True if this block, or the air touching it, is in a room without oxygen. */
    public static boolean airless(ServerLevel level, BlockPos pos) {
        World world = WORLDS.get(level);
        if (world == null || !world.anyDead) {
            return false;
        }
        for (Room room : world.rooms) {
            if (!room.dead) {
                continue;
            }
            if (room.cells.contains(pos)) {
                return true;
            }
            for (Direction side : Direction.values()) {
                if (room.cells.contains(pos.relative(side))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void consume(Room room, double units) {
        if (!room.leaking) {
            room.air = Math.max(0, room.air - units / Math.max(1, room.cells.size()));
        }
    }

    /** Jets of gas thrown out of the open side of a ventilation port. */
    private static void blow(ServerLevel level, BlockPos vent, Direction side, boolean smoky) {
        double x = vent.getX() + 0.5 + side.getStepX() * 0.55;
        double y = vent.getY() + 0.5 + side.getStepY() * 0.55;
        double z = vent.getZ() + 0.5 + side.getStepZ() * 0.55;
        for (int i = 0; i < 24; i++) {
            // With a count of zero the offsets are the velocity.
            level.sendParticles(smoky ? (i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CAMPFIRE_COSY_SMOKE)
                            : ParticleTypes.CLOUD,
                    x + (level.random.nextDouble() - 0.5) * 0.4, y + (level.random.nextDouble() - 0.5) * 0.4,
                    z + (level.random.nextDouble() - 0.5) * 0.4, 0,
                    side.getStepX() + (level.random.nextDouble() - 0.5) * 0.5,
                    side.getStepY() + (level.random.nextDouble() - 0.5) * 0.5 + 0.15,
                    side.getStepZ() + (level.random.nextDouble() - 0.5) * 0.5, 0.05 + level.random.nextDouble() * 0.2);
        }
        level.playSound(null, vent, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25F, 0.6F);
    }

    /** Oxygen used per second, or 0 if the block holds no flame. */
    private static int flame(BlockState state) {
        if (state.getBlock() instanceof BaseFireBlock) {
            return 10;
        }
        if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof LanternBlock) {
            return  3;
        }
        if (state.getBlock() instanceof CampfireBlock && state.getValue(BlockStateProperties.LIT)) {
            return 6;
        }
        return state.getBlock() instanceof AbstractCandleBlock && state.getValue(BlockStateProperties.LIT) ? 1 : 0;
    }

    private static void extinguish(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof BaseFireBlock) {
            level.removeBlock(pos, false);
        } else if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof LanternBlock) {
            level.destroyBlock(pos, true);
        } else if (state.hasProperty(BlockStateProperties.LIT)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, false), 3);
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.2F);
    }

    /** Flames near players. They are not block entities, so the area is scanned. */
    private static void flames(ServerLevel level, World world) {
        Map<Room, int[]> found = new HashMap<>();
        List<BlockPos> dying = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Set<SectionPos> sections = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            BlockPos at = player.blockPosition();
            SectionPos.betweenClosedStream(at.getX() - 12 >> 4, at.getY() - 6 >> 4, at.getZ() - 12 >> 4,
                    at.getX() + 12 >> 4, at.getY() + 6 >> 4, at.getZ() + 12 >> 4).forEach(sections::add);
        }
        for (SectionPos section : sections) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(section.x(), section.z());
            if (chunk == null || section.y() < level.getMinSection() || section.y() >= level.getMaxSection()) {
                continue;
            }
            LevelChunkSection blocks = chunk.getSection(chunk.getSectionIndexFromSectionY(section.y()));
            // Most sections are ruled out here by their palette, without looking at a single block.
            if (!blocks.maybeHas(state -> flame(state) != 0)) {
                continue;
            }
            for (int i = 0; i < 4096; i++) {
                BlockState state = blocks.getBlockState(i & 15, i >> 8, i >> 4 & 15);
                int use = flame(state);
                if (use == 0) {
                    continue;
                }
                int x = section.minBlockX() + (i & 15), y = section.minBlockY() + (i >> 8),
                        z = section.minBlockZ() + (i >> 4 & 15);
                pos.set(x, y, z);
                        Room room = roomAt(world, pos);
                        if (room != null) {
                            if (room.dead) {
                                dying.add(pos.immutable());
                                continue;
                            }
                            consume(room, use);
                            boolean fire = state.getBlock() instanceof BaseFireBlock;
                            if (fire || state.getBlock() instanceof TorchBlock) {
                                found.computeIfAbsent(room, key -> new int[2])[fire ? 1 : 0]++;
                            }
                        } else if (world.fill == null && world.requests.isEmpty() && !world.open.containsKey(pos)
                                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > y) {
                            BlockPos start = pos.immutable();
                            world.pending.put(start, state.getBlock() instanceof BaseFireBlock ? 5.0 : 1.0);
                            world.requests.add(start);
                        }
            }
        }
        dying.forEach(p -> extinguish(level, p));
        found.forEach((room, count) -> {
            int size = Math.max(1, room.cells.size());
            if (count[1] > 0) {
                room.density = Math.min(100, room.density + Math.min(12.0, 500.0 * count[1] / size));
            }
            // 0.5 makes up for the natural settling in a closed room.
            if (count[0] > 0 && !room.leaking && room.density < TORCH_LIMIT) {
                room.density = Math.min(TORCH_LIMIT, room.density + 0.5 + Math.min(1.0, 30.0 * count[0] / size));
            }
        });
    }

    /** Advances the current fill by at most FLOOD_BUDGET cells. */
    private static void fill(ServerLevel level, World world) {
        if (world.saved == null) {
            world.saved = AirData.get(level).load();
        }
        if (world.fill == null) {
            var next = world.requests.iterator();
            if (!next.hasNext()) {
                return;
            }
            BlockPos start = next.next();
            next.remove();
            if (!level.isLoaded(start) || !passable(level, start)) {
                world.pending.remove(start);
                return;
            }
            world.fill = new Fill(start);
        }
        Fill fill = world.fill;
        for (int i = 0; i < FLOOD_BUDGET && !fill.queue.isEmpty(); i++) {
            BlockPos pos = fill.queue.poll();
            if (pos.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())) {
                escaped(world, fill);
                world.saved.keySet().removeAll(fill.cells);
                return;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (fill.cells.contains(next) || fill.walls.contains(next)) {
                    continue;
                }
                if (!level.isLoaded(next) || fill.cells.size() > MAX_ROOM) {
                    escaped(world, fill);
                    return;
                }
                if (passable(level, next)) {
                    fill.cells.add(next);
                    fill.queue.add(next);
                } else {
                    fill.walls.add(next);
                }
            }
        }
        if (fill.queue.isEmpty()) {
            closed(level, world, fill);
        }
    }

    /** The space is open to the outside: rooms that are part of it start leaking. */
    private static void escaped(World world, Fill fill) {
        for (Room room : world.rooms) {
            if (room.cells.contains(fill.start)) {
                room.leaking = true;
            }
        }
        world.pending.remove(fill.start);
        for (BlockPos cell : fill.cells) {
            world.open.put(cell, seconds + 15);
        }
        world.fill = null;
    }

    static boolean glass(BlockState state) {
        return state.getSoundType() == SoundType.GLASS && !state.canOcclude();
    }

    /** Smoke of all old rooms inside the new space is spread evenly over it. */
    private static void closed(ServerLevel level, World world, Fill fill) {
        Room room = new Room(fill.cells, fill.walls);
        double mass = 0;
        double air = 0;
        double dust = 0;
        long covered = 0;
        List<Room> replaced = new ArrayList<>();
        for (Room old : world.rooms) {
            long common = old.cells.stream().filter(fill.cells::contains).count();
            if (common > 0) {
                mass += old.density * common;
                air += old.air * common;
                dust += old.dust * common;
                covered += common;
                replaced.add(old);
            }
        }
        world.rooms.removeAll(replaced);
        Double waiting = world.pending.remove(fill.start);
        room.density = Math.min(100, mass / fill.cells.size() + (waiting == null ? 0 : waiting));
        room.air = Math.min(100, (air + 100.0 * Math.max(0, fill.cells.size() - covered))
                / Math.max(fill.cells.size(), covered));
        room.dust = dust / fill.cells.size();
        for (var saved = world.saved.entrySet().iterator(); saved.hasNext();) {
            var entry = saved.next();
            if (fill.cells.contains(entry.getKey())) {
                room.air = Math.min(room.air, entry.getValue());
                saved.remove();
            }
        }
        for (BlockPos wall : room.walls) {
            BlockState state = level.getBlockState(wall);
            if (state.getBlock() instanceof VentPortBlock) {
                room.vents.add(wall);
            } else if (glass(state) && glass(level.getBlockState(wall.above()))) {
                room.glass.add(wall);
            }
        }
        room.watch.addAll(room.walls);
        room.watch.addAll(room.cells);
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos pos : room.watch) {
            if (door(level, pos)) {
                room.doors.add(pos);
            }
            minX = Math.min(minX, pos.getX());
            minY = Math.min(minY, pos.getY());
            minZ = Math.min(minZ, pos.getZ());
            maxX = Math.max(maxX, pos.getX());
            maxY = Math.max(maxY, pos.getY());
            maxZ = Math.max(maxZ, pos.getZ());
        }
        room.bounds = new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
        // Keep the work per tick bounded: forget the freshest air first.
        if (world.rooms.size() >= 64) {
            world.rooms.stream().filter(r -> r.density <= 0)
                    .max(java.util.Comparator.comparingDouble((Room r) -> r.air)).ifPresent(world.rooms::remove);
        }
        world.rooms.add(room);
        // A wall built through a room leaves a second part: fill that one too.
        for (Room old : replaced) {
            for (BlockPos cell : old.cells) {
                if (!fill.cells.contains(cell) && !fill.walls.contains(cell) && passable(level, cell)) {
                    Room rest = new Room(new HashSet<>(old.cells), new HashSet<>());
                    rest.cells.removeAll(fill.cells);
                    rest.watch.addAll(rest.cells);
                    rest.density = old.density;
                    rest.air = old.air;
                    rest.dust = old.dust;
                    rest.bounds = old.bounds;
                    rest.dirty = true;
                    world.rooms.add(rest);
                    break;
                }
            }
        }
        world.fill = null;
    }

    private static void sources(ServerLevel level, World world) {
        Set<BlockPos> done = new HashSet<>();
        for (ServerPlayer player : level.players()) {
            int cx = player.chunkPosition().x;
            int cz = player.chunkPosition().z;
            for (int x = cx - 2; x <= cx + 2; x++) {
                for (int z = cz - 2; z <= cz + 2; z++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) {
                        continue;
                    }
                    for (BlockEntity entity : new ArrayList<>(chunk.getBlockEntities().values())) {
                        if (done.add(entity.getBlockPos())) {
                            addSource(level, world, entity);
                        }
                    }
                }
            }
        }
    }

    private static void addSource(ServerLevel level, World world, BlockEntity entity) {
        BlockState state = entity.getBlockState();
        BlockPos pos = entity.getBlockPos();
        Set<BlockPos> blocks = new HashSet<>();
        BlockPos fallback;
        int power;
        if (entity instanceof FurnaceBlockEntity) {
            if (!state.getValue(BlockStateProperties.LIT)) {
                return;
            }
            BlockPos center = pos.below();
            for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
                if (!p.equals(center)) {
                    blocks.add(p.immutable());
                }
            }
            fallback = pos.above();
            if (!passable(level, fallback)) {
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    if (passable(level, center.relative(side, 2))) {
                        fallback = center.relative(side, 2);
                        break;
                    }
                }
            }
            power = 4;
            FireHazard.tick(level, pos.below(2));
        } else if (entity instanceof StirlingBlockEntity engine) {
            if (state.getValue(StirlingBlock.PART) != StirlingBlock.MASTER || !engine.isLit()) {
                return;
            }
            Direction facing = state.getValue(StirlingBlock.FACING);
            for (int part = 0; part < 12; part++) {
                blocks.add(StirlingBlock.partPos(pos, facing, part));
            }
            // Above the stack.
            fallback = StirlingBlock.offset(pos, facing, -1, 2, 1);
            if (!passable(level, fallback)) {
                fallback = StirlingBlock.offset(pos, facing, -1, 0, -1);
            }
            power = 2;
            FireHazard.tick(level, pos);
        } else if (state.getBlock() instanceof AbstractFurnaceBlock) {
            if (!state.getValue(BlockStateProperties.LIT)) {
                return;
            }
            blocks.add(pos);
            fallback = passable(level, pos.above()) ? pos.above()
                    : pos.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
            if (!passable(level, fallback)) {
                for (Direction side : Direction.values()) {
                    if (passable(level, pos.relative(side))) {
                        fallback = pos.relative(side);
                        break;
                    }
                }
            }
            power = state.is(Blocks.FURNACE) ? 1 : 2;
            FireHazard.tick(level, pos);
        } else {
            return;
        }
        // The fire takes its air from the first room that touches the machine.
        search:
        for (BlockPos block : blocks) {
            for (Direction side : Direction.values()) {
                Room room = roomAt(world, block.relative(side));
                if (room != null) {
                    consume(room, power * 10);
                    break search;
                }
            }
        }
        Set<BlockPos> exits = ExhaustPipeBlock.exits(level, blocks);
        if (exits.isEmpty()) {
            exits = Set.of(fallback);
        }
        for (BlockPos exit : exits) {
            if (!passable(level, exit)) {
                continue;
            }
            Room room = roomAt(world, exit);
            int size = room == null ? 100 : room.cells.size();
            double inflow = Math.max(2.0, Math.min(12.0, power * 600.0 / size / exits.size()));
            if (room != null) {
                room.density = Math.min(100, room.density + inflow);
            } else if (level.getHeight(Heightmap.Types.MOTION_BLOCKING, exit.getX(), exit.getZ()) > exit.getY()) {
                // Under a roof: find the room. Under the open sky the smoke is simply gone.
                world.pending.put(exit, inflow);
                world.requests.add(exit);
            }
        }
    }

    private static void vent(ServerLevel level, World world, Room room) {
        if (room.leaking) {
            // Slow draught: a single open door takes about a minute to clear a smoky room.
            double share = Math.min(0.12, LEAK_PER_OPENING * Math.max(2, room.openings.size()));
            room.density -= room.density * share + 0.3;
            room.air = Math.min(100, room.air + 10);
        } else {
            room.density -= 0.5;
            int working = 0;
            for (BlockPos vent : room.vents) {
                for (Direction side : Direction.values()) {
                    BlockPos out = vent.relative(side);
                    // A vent works when another side of it has air outside the room.
                    if (!room.cells.contains(out) && level.isLoaded(out) && passable(level, out)) {
                        working++;
                        if (room.density > 1 || room.dust > 1 || room.air < 99) {
                            blow(level, vent, side, room.density > 1 || room.dust > 1);
                        }
                        break;
                    }
                }
            }
            if (working > 0) {
                room.air = Math.min(100, room.air + 80.0 * working / Math.max(1, room.cells.size()) + 0.3);
                double share = Math.min(0.45, 0.12 * working);
                room.density -= room.density * share + working;
                room.dust -= room.dust * share + working;
            }
        }
        room.dust = Math.max(0, room.dust - (room.leaking ? 4 : 0.1));
        room.density = Math.max(0, room.density);
        boolean occupied = level.players().stream()
                .anyMatch(p -> room.cells.contains(BlockPos.containing(p.getEyePosition())));
        if (room.density <= 0 && room.dust <= 0 && room.air >= 99.5
                && (room.leaking || !occupied && seconds - room.seen > 3)) {
            world.rooms.remove(room);
            return;
        }
        for (BlockPos opening : room.openings) {
            for (Direction side : Direction.values()) {
                BlockPos inside = opening.relative(side);
                if (!room.cells.contains(inside)) {
                    continue;
                }
                Direction out = side.getOpposite();
                for (int i = 0; i < 6; i++) {
                    // With count 0 the offsets are the direction of flight.
                    level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            opening.getX() + 0.2 + level.random.nextDouble() * 0.6,
                            opening.getY() + 0.3 + level.random.nextDouble() * 0.6,
                            opening.getZ() + 0.2 + level.random.nextDouble() * 0.6,
                            0, out.getStepX(), out.getStepY() + 0.2, out.getStepZ(), 0.08);
                }
                break;
            }
        }
    }

    private static void showSmoke(ServerLevel level, Room room) {
        if (room.cells.isEmpty()) {
            return;
        }
        int count = (int) Math.min(80, room.cells.size() * room.density / 250);
        if (count <= 0) {
            return;
        }
        List<BlockPos> cells = new ArrayList<>(room.cells);
        for (int i = 0; i < count; i++) {
            BlockPos cell = cells.get(level.random.nextInt(cells.size()));
            level.sendParticles(room.density > 45 && i % 2 == 0 ? ParticleTypes.LARGE_SMOKE
                            : ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    cell.getX() + 0.5, cell.getY() + 0.3, cell.getZ() + 0.5, 1, 0.3, 0.2, 0.3, 0.002);
        }
    }

    private static void soot(ServerLevel level, Room room) {
        if (seconds % 5 != 0 || room.leaking || room.density < 30 || room.walls.isEmpty()) {
            return;
        }
        int attempts = room.density > 60 ? 12 : 6;
        for (int i = 0; i < attempts; i++) {
            BlockPos wall = room.watch.get(level.random.nextInt(room.walls.size()));
            Direction face = Direction.getRandom(level.random);
            // Any block with a shape takes soot: slabs, stairs, panes and fences too.
            if (room.cells.contains(wall.relative(face)) && level.isLoaded(wall)
                    && !level.getBlockState(wall).getShape(level, wall).isEmpty()) {
                SootData.get(level).add(wall, face);
            }
        }
    }

    private static DamageSource damage(ServerLevel level) {
        return damage(level, DAMAGE);
    }

    private static DamageSource damage(ServerLevel level, ResourceKey<DamageType> type) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(type));
    }

    private static void cough(ServerLevel level, LivingEntity entity, Lungs lungs) {
        if (lungs.exposure >= 30 && seconds >= lungs.nextCough) {
            level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(), IndustrialMod.COUGH_SOUND.get(),
                    SoundSource.NEUTRAL, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
            level.sendParticles(ParticleTypes.SMOKE, entity.getX(), entity.getEyeY(), entity.getZ(),
                    5, 0.1, 0.05, 0.1, 0.02);
            lungs.nextCough = seconds + 4 + level.random.nextInt(3);
        }
    }

    /** Villagers cough and suffer like players; animals only take slow damage. */
    private static void mobs(ServerLevel level, Room room) {
        if (room.bounds != null && room.dead) {
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, room.bounds,
                    e -> e.isAlive() && (e instanceof Animal || e instanceof AbstractVillager))) {
                if (room.cells.contains(BlockPos.containing(entity.getEyePosition()))) {
                    entity.hurt(damage(level, AIR_DAMAGE), 2.0F);
                    if (entity instanceof AbstractVillager villager) {
                        VillagerEscape.start(level, villager, room.cells, room.doors, room.openings, room.glass);
                    }
                }
            }
        }
        if (room.density <= 15 || room.bounds == null) {
            return;
        }
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, room.bounds,
                e -> e.isAlive() && (e instanceof Animal || e instanceof AbstractVillager))) {
            if (!room.cells.contains(BlockPos.containing(entity.getEyePosition()))) {
                continue;
            }
            Lungs lungs = LUNGS.computeIfAbsent(entity.getUUID(), id -> new Lungs());
            if (lungs.seen == seconds) {
                continue;
            }
            lungs.seen = seconds;
            lungs.exposure = Math.min(105, lungs.exposure + room.density / 12);
            if (entity instanceof AbstractVillager villager) {
                cough(level, entity, lungs);
                VillagerEscape.start(level, villager, room.cells, room.doors, room.openings, room.glass);
                if (seconds >= lungs.nextScream) {
                    level.playSound(null, entity.getX(), entity.getEyeY(), entity.getZ(),
                            IndustrialMod.VILLAGER_PANIC_SOUND.get(), SoundSource.NEUTRAL, 1.2F,
                            villager.isBaby() ? 1.3F : 1.0F);
                    lungs.nextScream = seconds + 7 + level.random.nextInt(6);
                }
                if (lungs.exposure >= 100) {
                    entity.hurt(damage(level), 2.0F);
                }
            } else if (lungs.exposure >= 60 && seconds % 2 == 0) {
                entity.hurt(damage(level), 1.0F);
            }
        }
    }

    private static void breathe(ServerLevel level, ServerPlayer player, World world) {
        Lungs lungs = LUNGS.computeIfAbsent(player.getUUID(), id -> new Lungs());
        lungs.seen = seconds;
        BlockPos head = BlockPos.containing(player.getEyePosition());
        double density = world.rooms.stream().filter(r -> r.cells.contains(head)).mapToDouble(r -> r.density)
                .max().orElse(0);
        boolean immune = player.isCreative() || player.isSpectator();
        Room around = roomAt(world, head);
        if (around != null && !around.leaking && !player.isSpectator() && player.isAlive()) {
            consume(around, 6);
            if (!immune && around.air < 15) {
                player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0, false, false, true));
                if (around.air < 5) {
                    player.hurt(damage(level, AIR_DAMAGE), 2.0F);
                }
            }
        }
        if (around != null && !immune && around.dust > 10 && level.random.nextInt(100) < around.dust) {
            BlackLung.inhale(player);
        }
        if (player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof GasMaskItem) {
            // The mask removes the smoke effect, so the client learns the level separately (soot on the lenses).
            Net.CHANNEL.send(new MaskPacket((int) density), PacketDistributor.PLAYER.with(player));
        }
        if (!player.isAlive() || immune) {
            lungs.exposure = 0;
            return;
        }
        ItemStack mask = player.getItemBySlot(EquipmentSlot.HEAD);
        boolean masked = mask.getItem() instanceof GasMaskItem;
        if (player.isSleeping() && !masked && density >= SLEEP_DEATH_DENSITY && player.getSleepTimer() >= 40) {
            player.hurt(damage(level, SLEEP_DAMAGE), Float.MAX_VALUE);
            return;
        }
        if (masked) {
            // Full protection; the filter wears out by one point per second spent in thick smoke.
            lungs.exposure = 0;
            player.removeEffect(IndustrialMod.SMOKE_EFFECT.getHolder().orElseThrow());
            if (density > 15) {
                mask.hurtAndBreak(1, player, EquipmentSlot.HEAD);
            }
            return;
        }
        lungs.exposure = density > 15
                ? Math.min(105, lungs.exposure + density / 12)
                : Math.max(0, lungs.exposure - 5);

        int stage = (int) Math.min(10, Math.max(density, lungs.exposure) / 10);
        if (stage > 0) {
            var effect = IndustrialMod.SMOKE_EFFECT.getHolder().orElseThrow();
            MobEffectInstance current = player.getEffect(effect);
            if (current != null && current.getAmplifier() > stage - 1) {
                player.removeEffect(effect);
            }
            player.addEffect(new MobEffectInstance(effect, 60, stage - 1, false, false, true));
        }
        cough(level, player, lungs);
        if (lungs.exposure >= 40) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0, false, false, true));
        }
        if (lungs.exposure >= 60) {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, false, false));
        }
        if (lungs.exposure >= 100 && density > 15) {
            player.hurt(damage(level), 2.0F);
        }
    }
}
