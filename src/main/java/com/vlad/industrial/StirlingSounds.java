package com.vlad.industrial;

import com.vlad.industrial.stirling.StirlingBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;

/** Client only: one seamless loop per running engine. */
public final class StirlingSounds {
    private static final Map<BlockPos, LoopingSound> PLAYING = new HashMap<>();

    private StirlingSounds() {
    }

    public static void keepPlaying(StirlingBlockEntity engine) {
        var sounds = Minecraft.getInstance().getSoundManager();
        BlockPos pos = engine.getBlockPos();
        LoopingSound current = PLAYING.get(pos);
        if (current != null && sounds.isActive(current)) {
            return;
        }
        LoopingSound sound = new LoopingSound(IndustrialMod.STIRLING_SOUND.get(), SoundSource.BLOCKS, 0.5F,
                () -> !engine.isRemoved() && engine.isRunning() && engine.getLevel() == Minecraft.getInstance().level)
                .at(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        PLAYING.put(pos.immutable(), sound);
        sounds.play(sound);
    }

    static void clear() {
        PLAYING.clear();
    }
}
