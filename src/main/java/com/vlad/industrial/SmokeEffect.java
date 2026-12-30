package com.vlad.industrial;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.effect.MobEffectCategory;

/** Slows the player and carries the smoke level to the client, where it drives the fog. */
public class SmokeEffect extends MobEffect {
    public SmokeEffect() {
        super(MobEffectCategory.HARMFUL, 0x3A3632);
        // 4% slower per smoke level, up to 40%.
        addAttributeModifier(Attributes.MOVEMENT_SPEED,
                ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "smoke_slow"),
                -0.04, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }
}
