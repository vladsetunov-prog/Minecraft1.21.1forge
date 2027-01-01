package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.HashMap;
import java.util.Map;

/** Oxygen of rooms, saved with the dimension so that rejoining does not refill them. */
class AirData extends SavedData {
    private Map<BlockPos, Double> rooms = new HashMap<>();

    static AirData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(AirData::new, AirData::read, null), "industrial_air");
    }

    private static AirData read(CompoundTag tag, HolderLookup.Provider registries) {
        AirData data = new AirData();
        long[] positions = tag.getLongArray("Pos");
        int[] air = tag.getIntArray("Air");
        for (int i = 0; i < Math.min(positions.length, air.length); i++) {
            data.rooms.put(BlockPos.of(positions[i]), air[i] / 100.0);
        }
        return data;
    }

    Map<BlockPos, Double> load() {
        return new HashMap<>(rooms);
    }

    void store(Map<BlockPos, Double> now) {
        if (!now.equals(rooms)) {
            rooms = now;
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] positions = new long[rooms.size()];
        int[] air = new int[rooms.size()];
        int i = 0;
        for (Map.Entry<BlockPos, Double> entry : rooms.entrySet()) {
            positions[i] = entry.getKey().asLong();
            air[i++] = (int) (entry.getValue() * 100);
        }
        tag.putLongArray("Pos", positions);
        tag.putIntArray("Air", air);
        return tag;
    }
}
