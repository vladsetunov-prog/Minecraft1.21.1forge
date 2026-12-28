package com.vlad.industrial;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Carries the smoke level to the client, where it drives the fog. */
public class SmokeEffect extends MobEffect {
    public SmokeEffect() {
        super(MobEffectCategory.HARMFUL, 0x3A3632);
    }
}
