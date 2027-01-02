package com.vlad.industrial;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class VaultScreen extends AbstractContainerScreen<VaultMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID,
            "textures/gui/vault.png");
    private static final int COLUMNS = 16, ROWS = 5;
    private EditBox search;
    private String query = "";
    /** 0 none, 1 by name, 2 by amount. */
    private int sort;
    private int scroll;

    public VaultScreen(VaultMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 320;
        imageHeight = 236;
    }

    @Override
    protected void init() {
        super.init();
        search = new EditBox(font, leftPos + 186, topPos + 12, 122, 12, Component.empty());
        search.setBordered(false);
        search.setResponder(text -> {
            query = text.toLowerCase(Locale.ROOT);
            scroll = 0;
        });
        search.setValue(query);
        addRenderableWidget(search);
    }

    private List<Integer> visible() {
        List<Integer> found = new ArrayList<>();
        for (int i = 0; i < VaultBlockEntity.SLOTS; i++) {
            ItemStack stack = menu.stored(i);
            if (!stack.isEmpty() && (query.isEmpty()
                    || stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(query))) {
                found.add(i);
            }
        }
        if (sort == 1) {
            found.sort(Comparator.comparing((Integer i) -> menu.stored(i).getHoverName().getString()));
        } else if (sort == 2) {
            found.sort(Comparator.comparingInt((Integer i) -> -menu.stored(i).getCount()));
        }
        return found;
    }

    private boolean over(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= leftPos + x && mouseX < leftPos + x + width && mouseY >= topPos + y
                && mouseY < topPos + y + height;
    }

    /** The stored slot under the mouse, or -1. */
    private int hovered(double mouseX, double mouseY, List<Integer> shown) {
        if (!over(mouseX, mouseY, 10, 52, COLUMNS * 18, ROWS * 18)) {
            return -1;
        }
        int index = scroll * COLUMNS + (int) (mouseY - topPos - 52) / 18 * COLUMNS
                + (int) (mouseX - leftPos - 10) / 18;
        return index < shown.size() ? shown.get(index) : -1;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int slot = hovered(mouseX, mouseY, visible());
        if (slot >= 0 && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, menu.stored(slot), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight, 512, 256);
        List<Integer> shown = visible();
        int hidden = Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - ROWS);
        scroll = Math.min(scroll, hidden);
        for (int i = 0; i < COLUMNS * ROWS && scroll * COLUMNS + i < shown.size(); i++) {
            ItemStack stack = menu.stored(shown.get(scroll * COLUMNS + i));
            int x = leftPos + 10 + i % COLUMNS * 18, y = topPos + 52 + i / COLUMNS * 18;
            if (!query.isEmpty()) {
                graphics.fill(x, y, x + 16, y + 16, 0x80F8D878);
            }
            graphics.renderItem(stack, x, y);
            graphics.renderItemDecorations(font, stack, x, y);
        }
        graphics.blit(TEXTURE, leftPos + 302, topPos + 52 + (hidden == 0 ? 0 : scroll * 70 / hidden), 320, 0, 8, 20,
                512, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 30, 9, 0x202428, false);
        int total = 0;
        for (int i = 0; i < VaultBlockEntity.SLOTS; i++) {
            total += menu.stored(i).getCount();
        }
        graphics.drawString(font, Component.translatable("gui.industrial.vault.capacity", total,
                VaultBlockEntity.CAPACITY), 10, 31, 0x303438, false);
        graphics.drawString(font, "[A-Z]", 176, 31, sort == 1 ? 0xB06010 : 0x303438, false);
        graphics.drawString(font, Component.translatable("gui.industrial.vault.count"), 212, 31,
                sort == 2 ? 0xB06010 : 0x303438, false);
        graphics.drawString(font, Component.translatable("gui.industrial.vault.clear"), 268, 31, 0x903028, false);
        graphics.drawString(font, playerInventoryTitle, 80, 143, 0x303438, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (over(mouseX, mouseY, 176, 29, 32, 12)) {
            sort = sort == 1 ? 0 : 1;
            return true;
        }
        if (over(mouseX, mouseY, 210, 29, 54, 12)) {
            sort = sort == 2 ? 0 : 2;
            return true;
        }
        if (over(mouseX, mouseY, 266, 29, 46, 12)) {
            search.setValue("");
            return true;
        }
        if (over(mouseX, mouseY, 10, 52, COLUMNS * 18, ROWS * 18)) {
            int id = -1;
            if (!menu.getCarried().isEmpty()) {
                id = button == 1 ? VaultMenu.DEPOSIT_ONE : VaultMenu.DEPOSIT_ALL;
            } else {
                int slot = hovered(mouseX, mouseY, visible());
                if (slot >= 0) {
                    if (hasShiftDown()) {
                        slotClicked(menu.slots.get(slot), slot, 0,
                                net.minecraft.world.inventory.ClickType.QUICK_MOVE);
                        return true;
                    }
                    id = slot * 2 + (button == 1 ? 1 : 0);
                }
            }
            if (id >= 0) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        // Releasing over the grid must not count as dropping the carried stack outside.
        if (over(mouseX, mouseY, 10, 52, COLUMNS * 18, ROWS * 18)) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        // Letters typed into the search box must not close the screen.
        if (search.isFocused() && key != 256) {
            search.keyPressed(key, scan, modifiers);
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
