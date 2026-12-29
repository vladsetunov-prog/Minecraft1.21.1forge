package com.vlad.industrial.stirling;

import com.vlad.industrial.IndustrialMod;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Coordinates are those of the 512x256 atlas and of the slots in StirlingMenu. */
public class StirlingScreen extends AbstractContainerScreen<StirlingMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/gui/stirling_engine.png");

    public StirlingScreen(StirlingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 316;
        imageHeight = 202;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void sprite(GuiGraphics graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(TEXTURE, leftPos + x, topPos + y, u, v, width, height, 512, 256);
    }

    /** A bar that fills from the bottom. */
    private void bar(GuiGraphics graphics, int x, int y, int u, int width, int height, int value, int max) {
        int filled = Math.max(0, Math.min(height, (int) ((long) value * height / max)));
        sprite(graphics, x, y + height - filled, u, height - filled, width, filled);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        sprite(graphics, 0, 0, 0, 0, imageWidth, imageHeight);
        bar(graphics, 24, 33, 320, 23, 57, menu.water(), StirlingBlockEntity.TANK);
        bar(graphics, 74, 33, 348, 5, 52, menu.temperature(), StirlingBlockEntity.MAX_TEMP);
        bar(graphics, 272, 33, 356, 15, 57, menu.energy(), StirlingBlockEntity.CAPACITY);
        if (menu.burnLeft() > 0 && menu.burnTotal() > 0) {
            int flame = Math.max(1, (menu.burnLeft() * 16 + menu.burnTotal() - 1) / menu.burnTotal());
            flame = Math.min(16, flame);
            sprite(graphics, 104, 66 + 16 - flame, 376, 16 - flame, 16, flame);
            sprite(graphics, 101, 88, 376, 20, Math.min(22, menu.burnLeft() * 22 / menu.burnTotal() + 1), 3);
        }
        if (menu.rate() > 0) {
            int step = (int) (System.currentTimeMillis() / 150 % 5);
            sprite(graphics, 190, 69, 376, 28, (step + 1) * 4, 7);
        }
    }

    private void text(GuiGraphics graphics, Component text, int centerX, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(centerX, y, 0);
        graphics.pose().scale(0.75F, 0.75F, 1);
        graphics.drawString(font, text, -font.width(text) / 2, 0, color, true);
        graphics.pose().popPose();
    }

    private static Component label(String key, Object... args) {
        return Component.translatable("gui.industrial.stirling." + key, args);
    }

    private Component status() {
        return label(menu.rate() > 0 ? "active" : menu.burnLeft() > 0 ? "heating" : "idle");
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (topPos >= 11) {
            graphics.drawCenteredString(font, title, imageWidth / 2, -10, 0xFFFFFF);
        }
        graphics.blit(TEXTURE, 118, 6, menu.rate() > 0 ? 376 : 384, 40, 7, 7, 512, 256);
        text(graphics, status(), 165, 7, 0xFFFFFF);
        text(graphics, label("water"), 35, 18, 0xFFFFFF);
        text(graphics, label("temperature"), 77, 18, 0xFFFFFF);
        text(graphics, label("fuel"), 157, 14, 0xFFFFFF);
        text(graphics, label("fuel"), 111, 56, 0xFFFFFF);
        text(graphics, label("combustion"), 157, 98, 0xFFFFFF);
        text(graphics, label("slots"), 231, 34, 0xFFFFFF);
        text(graphics, label("energy"), 280, 18, 0xFFFFFF);
        text(graphics, Component.literal(menu.water() + " / " + StirlingBlockEntity.TANK + " mB"), 36, 101, 0xFFFFFF);
        text(graphics, Component.literal(menu.temperature() + "°C"), 77, 100, 0xFFFFFF);
        text(graphics, Component.literal("MAX " + StirlingBlockEntity.MAX_TEMP + "°C"), 77, 108, 0xAAB0B6);
        text(graphics, Component.literal(menu.energy() + " / " + StirlingBlockEntity.CAPACITY), 280, 100, 0xFFFFFF);
        text(graphics, Component.literal("+" + menu.rate() + " FE/t"), 280, 108, 0x8FE05A);
        graphics.drawCenteredString(font, playerInventoryTitle, 158, 111, 0xFFFFFF);
    }

    private boolean over(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width
                && mouseY >= topPos + y && mouseY < topPos + y + height;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        Component tip = null;
        if (over(mouseX, mouseY, 17, 28, 25, 68)) {
            tip = label("water_tip", menu.water(), StirlingBlockEntity.TANK);
        } else if (over(mouseX, mouseY, 68, 30, 18, 68)) {
            tip = label("temperature_tip", menu.temperature());
        } else if (over(mouseX, mouseY, 257, 28, 46, 68)) {
            tip = label("energy_tip", menu.energy(), StirlingBlockEntity.CAPACITY, menu.rate());
        } else if (over(mouseX, mouseY, 99, 66, 26, 27)) {
            tip = label("fuel_tip", menu.burnLeft() / 20);
        } else if (over(mouseX, mouseY, 131, 51, 54, 43)) {
            tip = status();
        }
        if (tip != null) {
            graphics.renderTooltip(font, tip, mouseX, mouseY);
        }
    }
}
