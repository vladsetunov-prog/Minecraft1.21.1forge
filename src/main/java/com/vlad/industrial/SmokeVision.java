package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side: the fog closes in and turns black gradually. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class SmokeVision {
    private static float amount;

    private SmokeVision() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            amount = 0;
            return;
        }
        MobEffectInstance effect = player.getEffect(IndustrialMod.SMOKE_EFFECT.getHolder().orElseThrow());
        float target = effect == null ? 0 : (effect.getAmplifier() + 1) / 10.0F;
        // The air itself is just as thick for somebody wearing a gas mask.
        target = Math.max(target, Math.min(1, GasHud.smokeAround()));
        amount += Mth.clamp(target - amount, -0.008F, 0.008F);
    }

    @SubscribeEvent
    public static void onFog(ViewportEvent.RenderFog event) {
        if (amount < 0.01F) {
            return;
        }
        float clear = (1 - amount) * (1 - amount);
        event.setNearPlaneDistance(event.getNearPlaneDistance() * clear);
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), 2.5F + 45.0F * clear));
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onFogColor(ViewportEvent.ComputeFogColor event) {
        if (amount < 0.01F) {
            return;
        }
        float blend = Math.min(1, amount * 2);
        float grey = 0.28F * (1 - amount);
        event.setRed(Mth.lerp(blend, event.getRed(), grey));
        event.setGreen(Mth.lerp(blend, event.getGreen(), grey));
        event.setBlue(Mth.lerp(blend, event.getBlue(), grey));
    }
}
