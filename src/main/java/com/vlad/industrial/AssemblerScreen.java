package com.vlad.industrial;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.List;

public class AssemblerScreen extends AbstractContainerScreen<AssemblerMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/gui/assembler.png");
    private static final int ROWS = 8;
    private int scroll;

    public AssemblerScreen(AssemblerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 320;
        imageHeight = 236;
    }

    private List<AssemblingRecipe> plans() {
        return AssemblingRecipe.all(minecraft.level).stream().map(r -> r.value()).toList();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        var plans = plans();
        for (int row = 0; row < ROWS && row + scroll < plans.size(); row++) {
            if (over(mouseX, mouseY, 7, 33 + row * 22, 94, 22)) {
                graphics.renderTooltip(font, plans.get(row + scroll).result(), mouseX, mouseY);
            }
        }
        if (over(mouseX, mouseY, 285, 100, 18, 18) && !menu.fast()) {
            graphics.renderTooltip(font, Component.translatable("gui.industrial.assembler.upgrade"), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void sprite(GuiGraphics graphics, int x, int y, int u, int v, int width, int height) {
        graphics.blit(TEXTURE, leftPos + x, topPos + y, u, v, width, height, 512, 256);
    }

    private void small(GuiGraphics graphics, Component text, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(0.65F, 0.65F, 1);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        sprite(graphics, 0, 0, 0, 0, imageWidth, imageHeight);
        var plans = plans();
        if (plans.isEmpty()) {
            return;
        }
        int selected = Math.min(menu.selected(), plans.size() - 1);
        AssemblingRecipe plan = plans.get(selected);
        if (selected >= scroll && selected < scroll + ROWS) {
            sprite(graphics, 7, 33 + (selected - scroll) * 22, 320, 80, 94, 22);
        }
        // Scroll bar.
        int hidden = Math.max(0, plans.size() - ROWS);
        sprite(graphics, 102, 33 + (hidden == 0 ? 0 : scroll * 152 / hidden), 420, 80, 3, 24);

        float done = Math.min(1F, menu.progress() / (float) plan.ticks());
        sprite(graphics, 116, 100, 320, 0, (int) (done * 80), 6);
        int power = Math.min(66, menu.energy() * 66 / AssemblerBlockEntity.CAPACITY);
        sprite(graphics, 200, 32 + 66 - power, 320, 10 + 66 - power, 8, power);

        // The part appears layer by layer above the bed, under the moving nozzle.
        int visible = menu.ordered() || done > 0 ? Math.max(1, (int) (done * 40)) : 40;
        graphics.enableScissor(leftPos + 136, topPos + 44 + 40 - visible, leftPos + 176, topPos + 84);
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos + 136, topPos + 44, 0);
        graphics.pose().scale(2.5F, 2.5F, 1);
        graphics.renderItem(plan.result(), 0, 0);
        graphics.pose().popPose();
        graphics.disableScissor();
        int head = menu.ordered() ? (int) (Math.sin(System.currentTimeMillis() / 180.0) * 12) : 0;
        int nozzle = 84 - visible - 12;
        sprite(graphics, 148 + head, Math.max(32, nozzle), 430, 80, 16, 12);
        if (menu.ordered() && menu.progress() > 0) {
            sprite(graphics, 154 + head, Math.max(32, nozzle) + 12, 448, 80, 4, 4);
        }

        // Status lamps: power, heat, active.
        sprite(graphics, 250, 5, menu.energy() > 0 ? 330 : 320, 110, 10, 10);
        sprite(graphics, 274, 5, menu.ordered() && menu.progress() > 0 ? 350 : 340, 110, 10, 10);
        sprite(graphics, 298, 5, menu.ordered() ? 370 : 360, 110, 10, 10);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 24, 4, 0xFFFFFF, false);
        small(graphics, Component.translatable("gui.industrial.assembler.subtitle"), 24, 13, 0x98A4B0);
        small(graphics, Component.translatable("gui.industrial.assembler.power"), 246, 16, 0x98A4B0);
        small(graphics, Component.translatable("gui.industrial.assembler.heat"), 272, 16, 0x98A4B0);
        small(graphics, Component.translatable(menu.ordered() ? "gui.industrial.assembler.active"
                : "gui.industrial.assembler.idle"), 296, 16, 0x98A4B0);
        small(graphics, Component.translatable("gui.industrial.assembler.blueprints"), 10, 23, 0xC8D0D8);
        small(graphics, Component.translatable("gui.industrial.assembler.chamber"), 114, 23, 0xC8D0D8);
        small(graphics, Component.translatable("gui.industrial.assembler.requirements"), 222, 23, 0xC8D0D8);
        var plans = plans();
        if (plans.isEmpty()) {
            return;
        }
        for (int row = 0; row < ROWS && row + scroll < plans.size(); row++) {
            ItemStack stack = plans.get(row + scroll).result();
            graphics.renderItem(stack, 9, 36 + row * 22);
            var lines = font.split(stack.getHoverName(), 108);
            for (int line = 0; line < Math.min(2, lines.size()); line++) {
                graphics.pose().pushPose();
                graphics.pose().translate(28, 38 + row * 22 + line * 7, 0);
                graphics.pose().scale(0.65F, 0.65F, 1);
                graphics.drawString(font, lines.get(line), 0, 0, 0xFFFFFF, false);
                graphics.pose().popPose();
            }
        }
        AssemblingRecipe plan = plans.get(Math.min(menu.selected(), plans.size() - 1));
        for (int i = 0; i < Math.min(4, plan.costs().size()); i++) {
            AssemblingRecipe.Cost cost = plan.costs().get(i);
            ItemStack[] options = cost.ingredient().getItems();
            if (options.length == 0) {
                continue;
            }
            int have = menu.have(cost);
            boolean enough = have >= cost.count();
            graphics.renderItem(options[0], 222, 32 + i * 16);
            small(graphics, Component.literal(cost.count() + "x ").append(options[0].getHoverName()), 241, 34 + i * 16,
                    0xFFFFFF);
            small(graphics, Component.literal(Math.min(have, cost.count()) + "/" + cost.count()
                    + (enough ? " \u2714" : " \u2718")), 241, 41 + i * 16, enough ? 0x6CE06C : 0xE0645A);
        }
        small(graphics, Component.translatable("gui.industrial.assembler.output"), 250, 90, 0xC8D0D8);
        small(graphics, Component.translatable("gui.industrial.assembler.boost"), 282, 119, 0x98A4B0);

        int percent = menu.progress() * 100 / plan.ticks();
        int seconds = (plan.ticks() - menu.progress()) / (menu.fast() ? 40 : 20);
        small(graphics, Component.translatable("gui.industrial.assembler.progress", percent), 116, 91, 0xFFC846);
        small(graphics, Component.literal(String.format("%02d:%02d", seconds / 60, seconds % 60)), 176, 91, 0xFFFFFF);
        small(graphics, Component.translatable("gui.industrial.assembler.print"), 120, 111, 0x1A1208);
        small(graphics, Component.translatable("gui.industrial.assembler.pause"), 152, 111, 0xFFFFFF);
        small(graphics, Component.translatable("gui.industrial.assembler.cancel"), 184, 111, 0xFFFFFF);
        small(graphics, Component.literal(menu.repeat() ? "\u221e" : "x1"), 116, 121, 0xFFC846);
        small(graphics, Component.translatable("gui.industrial.assembler.speed", menu.fast() ? 200 : 100), 130, 121,
                0xC8D0D8);
        small(graphics, Component.literal(menu.energy() / 1000 + "k FE"), 184, 121, 0xC8D0D8);
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y
                && mouseY < topPos + y + height;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (over(mouseX, mouseY, 6, 20, 100, 212)) {
            scroll = Math.max(0, Math.min(Math.max(0, plans().size() - ROWS), scroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int id = over(mouseX, mouseY, 116, 108, 32, 11) ? 100 : over(mouseX, mouseY, 150, 108, 30, 11) ? 102
                : over(mouseX, mouseY, 182, 108, 30, 11) ? 101 : over(mouseX, mouseY, 114, 119, 13, 9) ? 103 : -1;
        for (int row = 0; row < ROWS && row + scroll < plans().size(); row++) {
            if (over(mouseX, mouseY, 7, 33 + row * 22, 94, 22)) {
                id = row + scroll;
            }
        }
        if (id >= 0 && button == 0) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
