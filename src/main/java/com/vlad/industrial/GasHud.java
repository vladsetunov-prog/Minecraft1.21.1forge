package com.vlad.industrial;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client only: the panel shown while a gas detector is in either hand and something is wrong with the air. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID, value = Dist.CLIENT)
public final class GasHud {
    private static int oxygen = 100, smoke, dust, fresh;

    private GasHud() {
    }

    static void accept(GasPacket packet) {
        oxygen = packet.oxygen();
        smoke = packet.smoke();
        dust = packet.dust();
        fresh = 30;
    }

    /** Smoke in the air around the player, whatever is on their face. */
    static float smokeAround() {
        return fresh > 0 ? smoke / 100F : 0;
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent.Post event) {
        if (fresh > 0 && !Minecraft.getInstance().isPaused()) {
            fresh--;
        }
    }

    @SubscribeEvent
    public static void onHud(CustomizeGuiOverlayEvent.Chat event) {
        Minecraft minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        if (player == null || minecraft.options.hideGui || fresh <= 0
                || !player.getMainHandItem().is(IndustrialMod.GAS_DETECTOR.get())
                && !player.getOffhandItem().is(IndustrialMod.GAS_DETECTOR.get())) {
            return;
        }
        int rows = (oxygen < 100 ? 1 : 0) + (smoke > 0 ? 1 : 0) + (dust > 0 ? 1 : 0);
        if (rows == 0) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int x = 6, y = graphics.guiHeight() / 2 - rows * 11;
        int height = rows * 22 + 16 + (oxygen < 40 ? 10 : 0);
        graphics.fill(x - 2, y - 14, x + 112, y - 14 + height, 0xC0101418);
        graphics.fill(x - 2, y - 14, x + 112, y - 13, 0xFFC8783C);
        graphics.drawString(minecraft.font, Component.translatable("item.industrial.gas_detector"), x + 2, y - 11,
                0xFFC8D0D8, false);
        if (oxygen < 100) {
            y = row(graphics, x, y, "hud.industrial.oxygen", oxygen, oxygen < 40 ? 0xFFE04438 : 0xFF48C8F0);
        }
        if (smoke > 0) {
            y = row(graphics, x, y, "hud.industrial.smoke", smoke, 0xFFB0A8A0);
        }
        if (dust > 0) {
            y = row(graphics, x, y, "hud.industrial.dust", dust, 0xFF9A7048);
        }
        if (oxygen < 40) {
            graphics.drawString(minecraft.font, Component.translatable("hud.industrial.low"), x + 2, y + 1,
                    (System.currentTimeMillis() / 400 & 1) == 0 ? 0xFFFF5040 : 0xFFFFD040, false);
        }
    }

    private static int row(GuiGraphics graphics, int x, int y, String key, int value, int colour) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, Component.translatable(key), x + 2, y + 2, 0xFFFFFFFF, false);
        String text = value + "%";
        graphics.drawString(font, text, x + 108 - font.width(text), y + 2, colour, false);
        graphics.fill(x + 2, y + 13, x + 108, y + 18, 0xFF2A3038);
        graphics.fill(x + 2, y + 13, x + 2 + Math.min(106, value * 106 / 100), y + 18, colour);
        return y + 22;
    }
}
