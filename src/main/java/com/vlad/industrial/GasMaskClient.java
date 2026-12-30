package com.vlad.industrial;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side of the gas mask: breathing, the edge of the mask and soot settling on the lenses. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class GasMaskClient {
    public static final KeyMapping WIPE = new KeyMapping("key.industrial.wipe_mask", InputConstants.KEY_V,
            "key.categories.industrial");
    private static final ResourceLocation VIGNETTE = texture("mask_vignette");
    private static final ResourceLocation LENS_SOOT = texture("mask_soot");

    private static int density;
    private static int fresh;
    private static float soot;
    private static LoopingSound breathing;

    private GasMaskClient() {
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "textures/misc/" + name + ".png");
    }

    static void accept(int smoke) {
        density = smoke;
        // Sent once a second; the value expires if the packets stop.
        fresh = 30;
    }

    private static boolean wearing() {
        var player = Minecraft.getInstance().player;
        return player != null && player.isAlive()
                && player.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof GasMaskItem;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.isPaused()) {
            return;
        }
        boolean wiped = false;
        while (WIPE.consumeClick()) {
            wiped = true;
        }
        if (!wearing()) {
            soot = 0;
            density = 0;
            return;
        }
        if (breathing == null || !minecraft.getSoundManager().isActive(breathing)) {
            breathing = new LoopingSound(IndustrialMod.MASK_SOUND.get(), SoundSource.PLAYERS, 0.35F,
                    GasMaskClient::wearing).inHead();
            minecraft.getSoundManager().play(breathing);
        }
        if (fresh > 0) {
            fresh--;
        } else {
            density = 0;
        }
        // Completely dirty after about 40 seconds in the thickest smoke.
        if (density > 15) {
            soot = Math.min(1, soot + density / 100.0F / 800);
        }
        if (wiped && soot > 0.02F) {
            soot = 0;
            minecraft.player.playSound(SoundEvents.BRUSH_GENERIC, 0.8F, 1.4F);
            minecraft.player.displayClientMessage(Component.translatable("message.industrial.mask_wiped"), true);
        }
    }

    /** Forge 52.1.0 has no overlay registration, so this draws just before the chat, which stays on top. */
    @SubscribeEvent
    public static void onHud(CustomizeGuiOverlayEvent.Chat event) {
        GuiGraphics graphics = event.getGuiGraphics();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui || !minecraft.options.getCameraType().isFirstPerson() || !wearing()) {
            return;
        }
        RenderSystem.enableBlend();
        if (soot > 0.01F) {
            draw(graphics, LENS_SOOT, soot * 0.92F);
        }
        draw(graphics, VIGNETTE, 1);
        graphics.setColor(1, 1, 1, 1);
        RenderSystem.disableBlend();
    }

    private static void draw(GuiGraphics graphics, ResourceLocation texture, float alpha) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        graphics.setColor(1, 1, 1, alpha);
        graphics.blit(texture, 0, 0, width, height, 0, 0, 256, 256, 256, 256);
    }
}
