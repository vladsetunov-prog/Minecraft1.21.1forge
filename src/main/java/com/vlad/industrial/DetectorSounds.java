package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;

/** Client only: one looping alarm per detector, cut off as soon as the smoke is gone. */
final class DetectorSounds {
    private static final Map<BlockPos, LoopingSound> PLAYING = new HashMap<>();

    private DetectorSounds() {
    }

    static void keepPlaying(DeviceBlockEntity detector) {
        var sounds = Minecraft.getInstance().getSoundManager();
        BlockPos pos = detector.getBlockPos();
        LoopingSound current = PLAYING.get(pos);
        if (current != null && sounds.isActive(current)) {
            return;
        }
        LoopingSound sound = new LoopingSound(IndustrialMod.DETECTOR_SOUND.get(), SoundSource.BLOCKS, 0.8F,
                () -> !detector.isRemoved() && detector.getBlockState().hasProperty(SmokeDetectorBlock.ALARM)
                        && detector.getBlockState().getValue(SmokeDetectorBlock.ALARM))
                .at(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        PLAYING.put(pos.immutable(), sound);
        sounds.play(sound);
    }

    static void clear() {
        PLAYING.clear();
    }
}
