package com.vlad.industrial;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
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
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Smoke in closed rooms. Once a second: find working furnaces near players, see where their smoke comes out,
 * fill closed rooms with it and apply the effects. Room smoke is not saved with the world.
 */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID)
public final class SmokeSystem {
    private static final int MAX_ROOM = 3000;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "smoke"));

    private static final class Room {
        private final Set<BlockPos> cells;
        private double density;

        private Room(Set<BlockPos> cells) {
            this.cells = cells;
        }
    }

    private static final class Lungs {
        private double exposure;
        private int nextCough;
    }

    private static final Map<ServerLevel, List<Room>> ROOMS = new HashMap<>();
    private static final Map<UUID, Lungs> PLAYERS = new HashMap<>();
    private static int timer;
    private static int seconds;

    private SmokeSystem() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent.Post event) {
        if (++timer < 20) {
            return;
        }
        timer = 0;
        seconds++;
        ROOMS.keySet().removeIf(level -> level.getServer() != event.getServer());
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.players().isEmpty()) {
                continue;
            }
            List<Room> rooms = updateRooms(level);
            ROOMS.put(level, rooms);
            rooms.forEach(room -> showSmoke(level, room));
            for (ServerPlayer player : level.players()) {
                breathe(level, player, rooms);
            }
        }
    }

    private static List<Room> updateRooms(ServerLevel level) {
        List<Room> old = ROOMS.getOrDefault(level, List.of());
        List<Room> result = new ArrayList<>();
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
                            addSource(level, entity, old, result);
                        }
                    }
                }
            }
        }
        // Rooms without a working furnace slowly clear, opened rooms clear fast.
        for (Room room : old) {
            if (result.stream().anyMatch(other -> other.cells.stream().anyMatch(room.cells::contains))) {
                continue;
            }
            BlockPos start = room.cells.stream().filter(cell -> passable(level, cell)).findFirst().orElse(null);
            Set<BlockPos> cells = start == null ? null : flood(level, start);
            Room next = new Room(cells == null ? room.cells : cells);
            next.density = room.density - (cells == null ? 15 : 1);
            if (next.density > 0) {
                result.add(next);
            }
        }
        return result;
    }

    private static void addSource(ServerLevel level, BlockEntity entity, List<Room> old, List<Room> result) {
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
        } else {
            return;
        }
        Set<BlockPos> exits = ExhaustPipeBlock.exits(level, blocks);
        if (exits.isEmpty()) {
            exits = Set.of(fallback);
        }
        for (BlockPos exit : exits) {
            if (!passable(level, exit)) {
                continue;
            }
            Room room = result.stream().filter(r -> r.cells.contains(exit)).findFirst().orElse(null);
            if (room == null) {
                Set<BlockPos> cells = flood(level, exit);
                if (cells == null) {
                    continue;
                }
                room = new Room(cells);
                for (Room before : old) {
                    if (before.cells.stream().anyMatch(cells::contains)) {
                        double share = Math.min(1.0, (double) before.cells.size() / cells.size());
                        room.density = Math.max(room.density, before.density * share);
                    }
                }
                result.add(room);
            }
            double inflow = Math.max(2.0, Math.min(12.0, power * 600.0 / room.cells.size() / exits.size()));
            room.density = Math.min(100, room.density + inflow);
        }
    }

    private static boolean passable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock) {
            return state.getValue(BlockStateProperties.OPEN);
        }
        if (state.getBlock() instanceof SlabBlock || state.getBlock() instanceof StairBlock
                || state.getBlock() instanceof IronBarsBlock && !state.is(Blocks.IRON_BARS)) {
            return false;
        }
        return !state.isCollisionShapeFullBlock(level, pos);
    }

    /** All air connected to the start, or null if the smoke escapes: open sky, unloaded area or a huge space. */
    private static Set<BlockPos> flood(ServerLevel level, BlockPos start) {
        Set<BlockPos> cells = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        cells.add(start);
        queue.add(start);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (pos.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())) {
                return null;
            }
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (cells.contains(next)) {
                    continue;
                }
                if (!level.isLoaded(next) || cells.size() > MAX_ROOM) {
                    return null;
                }
                if (passable(level, next)) {
                    cells.add(next);
                    queue.add(next);
                }
            }
        }
        return cells;
    }

    private static void showSmoke(ServerLevel level, Room room) {
        List<BlockPos> cells = new ArrayList<>(room.cells);
        int count = (int) Math.min(80, cells.size() * room.density / 250);
        for (int i = 0; i < count; i++) {
            BlockPos cell = cells.get(level.random.nextInt(cells.size()));
            level.sendParticles(room.density > 45 && i % 2 == 0 ? ParticleTypes.LARGE_SMOKE
                            : ParticleTypes.CAMPFIRE_COSY_SMOKE,
                    cell.getX() + 0.5, cell.getY() + 0.3, cell.getZ() + 0.5, 1, 0.3, 0.2, 0.3, 0.002);
        }
    }

    private static void breathe(ServerLevel level, ServerPlayer player, List<Room> rooms) {
        Lungs lungs = PLAYERS.computeIfAbsent(player.getUUID(), id -> new Lungs());
        BlockPos head = BlockPos.containing(player.getEyePosition());
        double density = rooms.stream().filter(r -> r.cells.contains(head)).mapToDouble(r -> r.density)
                .max().orElse(0);
        boolean immune = player.isCreative() || player.isSpectator();
        if (player.isAlive() && density >= 1) {
            player.displayClientMessage(Component.translatable(
                    immune ? "message.industrial.smoke_immune" : "message.industrial.smoke_level", (int) density), true);
        }
        if (!player.isAlive() || immune) {
            lungs.exposure = 0;
            return;
        }
        ItemStack mask = player.getItemBySlot(EquipmentSlot.HEAD);
        if (mask.getItem() instanceof GasMaskItem) {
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
        if (lungs.exposure >= 30 && seconds >= lungs.nextCough) {
            // Played in the world at the player, so everyone nearby hears it from the right place.
            level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), IndustrialMod.COUGH_SOUND.get(),
                    SoundSource.PLAYERS, 1.0F, 0.9F + level.random.nextFloat() * 0.2F);
            lungs.nextCough = seconds + 4 + level.random.nextInt(3);
        }
        if (lungs.exposure >= 60) {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0, false, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false, false));
        }
        if (lungs.exposure >= 100 && density > 15) {
            player.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DAMAGE)), 2.0F);
        }
    }
}
