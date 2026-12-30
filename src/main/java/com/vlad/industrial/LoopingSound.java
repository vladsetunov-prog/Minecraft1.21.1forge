package com.vlad.industrial;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.function.BooleanSupplier;

/** Client only: repeats while the condition holds. */
final class LoopingSound extends AbstractTickableSoundInstance {
    private final BooleanSupplier playing;

    LoopingSound(SoundEvent sound, SoundSource source, float volume, BooleanSupplier playing) {
        super(sound, source, SoundInstance.createUnseededRandom());
        this.playing = playing;
        this.volume = volume;
        this.looping = true;
        this.delay = 0;
    }

    /** Heard in the head, not from a place in the world. */
    LoopingSound inHead() {
        relative = true;
        attenuation = Attenuation.NONE;
        return this;
    }

    LoopingSound at(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    @Override
    public void tick() {
        if (!playing.getAsBoolean()) {
            stop();
        }
    }
}
