package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Soot on block faces: chunk -> block position -> bit per face. Saved with the dimension. */
public class SootData extends SavedData {
    private static final int MAX_PER_CHUNK = 2048;
    private final Map<Long, Map<Long, Byte>> chunks = new HashMap<>();
    private final Set<Long> unsent = new HashSet<>();

    public static SootData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SootData::new, SootData::load, null), "industrial_soot");
    }

    private static SootData load(CompoundTag tag, HolderLookup.Provider registries) {
        SootData data = new SootData();
        long[] positions = tag.getLongArray("Pos");
        byte[] masks = tag.getByteArray("Mask");
        for (int i = 0; i < Math.min(positions.length, masks.length); i++) {
            data.chunks.computeIfAbsent(ChunkPos.asLong(BlockPos.of(positions[i])), key -> new HashMap<>())
                    .put(positions[i], masks[i]);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        int size = chunks.values().stream().mapToInt(Map::size).sum();
        long[] positions = new long[size];
        byte[] masks = new byte[size];
        int i = 0;
        for (Map<Long, Byte> chunk : chunks.values()) {
            for (Map.Entry<Long, Byte> entry : chunk.entrySet()) {
                positions[i] = entry.getKey();
                masks[i++] = entry.getValue();
            }
        }
        tag.putLongArray("Pos", positions);
        tag.putByteArray("Mask", masks);
        return tag;
    }

    private void change(BlockPos pos, int mask) {
        long chunk = ChunkPos.asLong(pos);
        Map<Long, Byte> map = chunks.computeIfAbsent(chunk, key -> new HashMap<>());
        if (mask == 0) {
            map.remove(pos.asLong());
        } else {
            map.put(pos.asLong(), (byte) mask);
        }
        unsent.add(chunk);
        setDirty();
    }

    private int mask(BlockPos pos) {
        return chunks.getOrDefault(ChunkPos.asLong(pos), Map.of()).getOrDefault(pos.asLong(), (byte) 0);
    }

    public void add(BlockPos pos, Direction face) {
        int before = mask(pos);
        if ((before & 1 << face.ordinal()) == 0
                && (before != 0 || chunks.getOrDefault(ChunkPos.asLong(pos), Map.of()).size() < MAX_PER_CHUNK)) {
            change(pos, before | 1 << face.ordinal());
        }
    }

    public boolean scrape(BlockPos pos, Direction face) {
        int before = mask(pos);
        if ((before & 1 << face.ordinal()) == 0) {
            return false;
        }
        change(pos, before & ~(1 << face.ordinal()));
        return true;
    }

    private SootPacket packet(long chunk) {
        Map<Long, Byte> map = chunks.getOrDefault(chunk, Map.of());
        long[] positions = new long[map.size()];
        byte[] masks = new byte[map.size()];
        int i = 0;
        for (Map.Entry<Long, Byte> entry : map.entrySet()) {
            positions[i] = entry.getKey();
            masks[i++] = entry.getValue();
        }
        return new SootPacket(chunk, positions, masks);
    }

    @Mod.EventBusSubscriber(modid = IndustrialMod.MODID)
    public static final class Events {
        private static int timer;

        @SubscribeEvent
        public static void onWatch(ChunkWatchEvent.Watch event) {
            ServerPlayer player = event.getPlayer();
            SootData data = get(event.getLevel());
            long chunk = event.getPos().toLong();
            // Sent even when empty, so the client forgets soot of an earlier visit or another dimension.
            Net.CHANNEL.send(data.packet(chunk), PacketDistributor.PLAYER.with(player));
        }

        @SubscribeEvent
        public static void onTick(TickEvent.ServerTickEvent.Post event) {
            if (++timer < 10) {
                return;
            }
            timer = 0;
            for (ServerLevel level : event.getServer().getAllLevels()) {
                SootData data = get(level);
                for (long key : data.unsent) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
                    if (chunk != null) {
                        Net.CHANNEL.send(data.packet(key), PacketDistributor.TRACKING_CHUNK.with(chunk));
                    }
                }
                data.unsent.clear();
            }
        }

        private static void remove(ServerLevel level, BlockPos pos) {
            SootData data = get(level);
            if (data.mask(pos) != 0) {
                data.change(pos, 0);
            }
        }

        @SubscribeEvent
        public static void onBreak(BlockEvent.BreakEvent event) {
            if (event.getLevel() instanceof ServerLevel level) {
                remove(level, event.getPos());
            }
        }

        @SubscribeEvent
        public static void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (event.getLevel() instanceof ServerLevel level) {
                remove(level, event.getPos());
            }
        }
    }
}
