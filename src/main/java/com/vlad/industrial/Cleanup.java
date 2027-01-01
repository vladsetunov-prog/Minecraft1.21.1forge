package com.vlad.industrial;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client only: looping sounds hold on to the world that has just been left. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class Cleanup {
    private Cleanup() {
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        StirlingSounds.clear();
        DetectorSounds.clear();
        PrinterSounds.clear();
    }
}
