package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/** Sides disconnected with the wrench: one bit per direction. Blockstates stay as they were. */
public class CutData extends SavedData {
    private final Map<Long, Integer> cuts = new HashMap<>();

    private static CutData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(CutData::new, CutData::load, null), "industrial_cuts");
    }

    private static CutData load(CompoundTag tag, HolderLookup.Provider registries) {
        CutData data = new CutData();
        long[] positions = tag.getLongArray("Pos");
        int[] masks = tag.getIntArray("Mask");
        for (int i = 0; i < Math.min(positions.length, masks.length); i++) {
            data.cuts.put(positions[i], masks[i]);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("Pos", cuts.keySet().stream().mapToLong(Long::longValue).toArray());
        tag.putIntArray("Mask", cuts.keySet().stream().mapToInt(cuts::get).toArray());
        return tag;
    }

    public static boolean isCut(LevelAccessor level, BlockPos pos, Direction side) {
        return level instanceof ServerLevel server
                && (get(server).cuts.getOrDefault(pos.asLong(), 0) & 1 << side.ordinal()) != 0;
    }

    public static void set(ServerLevel level, BlockPos pos, Direction side, boolean cut) {
        CutData data = get(level);
        int before = data.cuts.getOrDefault(pos.asLong(), 0);
        int after = cut ? before | 1 << side.ordinal() : before & ~(1 << side.ordinal());
        if (after == before) {
            return;
        }
        if (after == 0) {
            data.cuts.remove(pos.asLong());
        } else {
            data.cuts.put(pos.asLong(), after);
        }
        data.setDirty();
    }

    public static void forget(LevelAccessor level, BlockPos pos) {
        if (level instanceof ServerLevel server && get(server).cuts.remove(pos.asLong()) != null) {
            get(server).setDirty();
        }
    }
}
