package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;

import java.util.HashMap;
import java.util.Map;

/** Client only: the motors while printing and a chime when an item is ready. */
final class PrinterSounds {
    private static final Map<BlockPos, LoopingSound> PLAYING = new HashMap<>();
    private static final Map<BlockPos, Long> STARTED = new HashMap<>();

    /** Where in the recording the machine is, in ticks: the print head moves to this. */
    static float phase(BlockPos pos, long time, float partialTick) {
        Long start = STARTED.get(pos);
        return (Math.max(0, time - (start == null ? 0 : start)) + partialTick) % PrinterMotion.X.length;
    }

    private PrinterSounds() {
    }

    static void tick(AssemblerBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        var level = machine.getLevel();
        if (machine.takeChime()) {
            level.playLocalSound(pos, IndustrialMod.PRINTER_DONE_SOUND.get(), SoundSource.BLOCKS, 0.7F, 1.0F, false);
        }
        if (!machine.isPrinting()) {
            return;
        }
        var sounds = Minecraft.getInstance().getSoundManager();
        LoopingSound current = PLAYING.get(pos);
        if (current != null && sounds.isActive(current)) {
            return;
        }
        LoopingSound sound = new LoopingSound(IndustrialMod.PRINTER_SOUND.get(), SoundSource.BLOCKS, 0.4F,
                () -> !machine.isRemoved() && machine.isPrinting() && machine.getLevel() == Minecraft.getInstance().level)
                .at(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        sound.loudness(() -> machine.getBlockState().hasProperty(AssemblerBlock.CLOSED)
                && machine.getBlockState().getValue(AssemblerBlock.CLOSED) ? 0.16F : 0.55F);
        PLAYING.put(pos.immutable(), sound);
        STARTED.put(pos.immutable(), level.getGameTime());
        sounds.play(sound);
    }

    static void clear() {
        PLAYING.clear();
        STARTED.clear();
    }
}
