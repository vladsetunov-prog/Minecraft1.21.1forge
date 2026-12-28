package com.vlad.industrial;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class FurnaceScreen extends AbstractContainerScreen<FurnaceMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "textures/gui/blast_furnace.png");

    public FurnaceScreen(FurnaceMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        part(graphics, 0, 0, 0, 0, 176, 166);
        // The grille glows while coal burns, the arrow shows smelting progress.
        if (menu.burnTime() > 0) {
            part(graphics, 22, 56, 176, 20, 16, 10);
        }
        int progress = menu.progress() * 22 / FurnaceBlockEntity.COOK_TIME;
        if (progress > 0) {
            part(graphics, 90, 34, 176, 0, progress, 16);
        }
    }

    /** The texture is drawn at double resolution: 512x512 pixels for a 256x256 GUI sheet. */
    private void part(GuiGraphics graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(TEXTURE, leftPos + x, topPos + y, width, height,
                u * 2.0F, v * 2.0F, width * 2, height * 2, 512, 512);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 88 - font.width(title) / 2, 6, 0xE8E0A8, true);
        graphics.drawString(font, Component.translatable("gui.industrial.fuel"), 9, 24, 0x2E2C22, false);
        graphics.drawString(font, playerInventoryTitle, 8, 72, 0x2E2C22, false);
    }
}
