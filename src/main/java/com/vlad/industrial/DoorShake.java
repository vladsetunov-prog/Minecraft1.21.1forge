package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client only: the camera jolts when a large door slams nearby. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class DoorShake {
    private static final int DURATION = 14;
    private static final double FULL = 3, REACH = 9;
    private static int left;
    private static float strength;

    private DoorShake() {
    }

    static void start(BlockPos door) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        double distance = player.position().distanceTo(Vec3.atCenterOf(door));
        float power = (float) Math.max(0, Math.min(1, (REACH - distance) / (REACH - FULL)));
        if (power > 0) {
            strength = left > 0 ? Math.max(strength, power) : power;
            left = DURATION;
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent.Post event) {
        if (left > 0 && !Minecraft.getInstance().isPaused()) {
            left--;
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        if (left <= 0) {
            return;
        }
        double time = left - event.getPartialTick();
        // Follows the "distortion effects" accessibility slider.
        float fade = (float) (Math.max(0, time / DURATION) * strength
                * Minecraft.getInstance().options.screenEffectScale().get());
        event.setPitch(event.getPitch() + (float) Math.sin(time * 2.7) * 2.2F * fade);
        event.setYaw(event.getYaw() + (float) Math.sin(time * 1.9) * 1.0F * fade);
        event.setRoll(event.getRoll() + (float) Math.sin(time * 2.3) * 2.5F * fade);
    }
}
