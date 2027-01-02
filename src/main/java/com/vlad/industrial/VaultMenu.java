package com.vlad.industrial;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The storage slots are synced by the game like any others but lie off the screen: the screen draws them in its
 * own order and asks for one by a button number (slot * 2, plus 1 for half a stack).
 */
public class VaultMenu extends AbstractContainerMenu {
    public static final int DEPOSIT_ALL = 10_000, DEPOSIT_ONE = 10_001;
    private static final int SLOTS = VaultBlockEntity.SLOTS;
    private final Container vault;

    public VaultMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(SLOTS));
    }

    VaultMenu(int id, Inventory inventory, Container vault) {
        super(IndustrialMod.VAULT_MENU.get(), id);
        this.vault = vault;
        for (int i = 0; i < SLOTS; i++) {
            addSlot(new Slot(vault, i, -10000, -10000));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 80 + col * 18, 154 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 80 + col * 18, 212));
        }
    }

    public ItemStack stored(int slot) {
        return slots.get(slot).getItem();
    }

    private int total() {
        int total = 0;
        for (int i = 0; i < SLOTS; i++) {
            total += vault.getItem(i).getCount();
        }
        return total;
    }

    /** Moves up to {@code amount} of the stack into the vault, shrinking it. */
    private void store(ItemStack stack, int amount) {
        int left = Math.min(Math.min(amount, stack.getCount()), VaultBlockEntity.CAPACITY - total());
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int i = 0; i < SLOTS && left > 0; i++) {
                ItemStack here = vault.getItem(i);
                if (pass == 0 && !here.isEmpty() && ItemStack.isSameItemSameComponents(here, stack)) {
                    int moved = Math.min(left, here.getMaxStackSize() - here.getCount());
                    if (moved > 0) {
                        vault.setItem(i, here.copyWithCount(here.getCount() + moved));
                        stack.shrink(moved);
                        left -= moved;
                    }
                } else if (pass == 1 && here.isEmpty()) {
                    int moved = Math.min(left, stack.getMaxStackSize());
                    vault.setItem(i, stack.copyWithCount(moved));
                    stack.shrink(moved);
                    left -= moved;
                }
            }
        }
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack carried = getCarried();
        if (id == DEPOSIT_ALL || id == DEPOSIT_ONE) {
            if (!carried.isEmpty()) {
                store(carried, id == DEPOSIT_ONE ? 1 : carried.getCount());
                setCarried(carried);
            }
            return true;
        }
        if (id < 0 || id >= SLOTS * 2 || !carried.isEmpty()) {
            return false;
        }
        ItemStack here = vault.getItem(id / 2);
        if (!here.isEmpty()) {
            setCarried(vault.removeItem(id / 2, id % 2 == 0 ? here.getCount() : (here.getCount() + 1) / 2));
        }
        return true;
    }

    /** A double click must not silently empty the vault. */
    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= SLOTS;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        if (index < SLOTS) {
            if (!moveItemStackTo(stack, SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            store(stack, stack.getCount());
        }
        slot.setChanged();
        // One pass is all there is to do: returning a stack would make the game repeat the move.
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return vault.stillValid(player);
    }
}
