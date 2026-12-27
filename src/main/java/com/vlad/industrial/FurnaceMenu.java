package com.vlad.industrial;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class FurnaceMenu extends AbstractContainerMenu {
    private static final int SIZE = FurnaceBlockEntity.SIZE;
    private final Container container;
    private final ContainerData data;

    public FurnaceMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(SIZE), new SimpleContainerData(2));
    }

    public FurnaceMenu(int id, Inventory inventory, Container container, ContainerData data) {
        super(IndustrialMod.FURNACE_MENU.get(), id);
        this.container = container;
        this.data = data;

        addSlot(fuelSlot(FurnaceBlockEntity.FUEL, 36, 35));
        addSlot(fuelSlot(FurnaceBlockEntity.RESERVE, 9, 35));
        addSlot(new Slot(container, FurnaceBlockEntity.INPUT, 67, 34) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.IRON_INGOT);
            }
        });
        addSlot(new Slot(container, FurnaceBlockEntity.OUTPUT, 126, 34) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 83 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 141));
        }
        addDataSlots(data);
    }

    private Slot fuelSlot(int index, int x, int y) {
        return new Slot(container, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return FurnaceBlockEntity.isFuel(stack);
            }
        };
    }

    public int burnTime() {
        return data.get(0);
    }

    public int progress() {
        return data.get(1);
    }

    @Override
    public boolean stillValid(Player player) {
        return container.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < SIZE) {
            if (!moveItemStackTo(stack, SIZE, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (FurnaceBlockEntity.isFuel(stack)) {
            if (!moveItemStackTo(stack, 0, 2, false)) {
                return ItemStack.EMPTY;
            }
        } else if (stack.is(Items.IRON_INGOT)) {
            if (!moveItemStackTo(stack, 2, 3, false)) {
                return ItemStack.EMPTY;
            }
        } else {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }
}
