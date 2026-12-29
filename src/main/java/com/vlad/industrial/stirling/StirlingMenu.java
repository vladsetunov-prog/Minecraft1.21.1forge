package com.vlad.industrial.stirling;

import com.vlad.industrial.IndustrialMod;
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
import net.minecraftforge.common.capabilities.ForgeCapabilities;

public class StirlingMenu extends AbstractContainerMenu {
    private final Container container;
    private final ContainerData data;

    public StirlingMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(StirlingBlockEntity.SIZE), new SimpleContainerData(7));
    }

    public StirlingMenu(int id, Inventory inventory, Container container, ContainerData data) {
        super(IndustrialMod.STIRLING_MENU.get(), id);
        this.container = container;
        this.data = data;
        container.startOpen(inventory.player);

        addSlot(new Slot(container, StirlingBlockEntity.FUEL, 149, 24) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return StirlingBlockEntity.isFuel(stack);
            }
        });
        addSlot(new Slot(container, StirlingBlockEntity.WATER_IN, 44, 39) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.WATER_BUCKET);
            }
        });
        addSlot(new Slot(container, StirlingBlockEntity.CHARGE, 223, 48) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getCapability(ForgeCapabilities.ENERGY).isPresent();
            }
        });
        addSlot(new Slot(container, StirlingBlockEntity.BUCKET_OUT, 223, 78) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 78 + col * 18, 122 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 78 + col * 18, 180));
        }
        addDataSlots(data);
    }

    Container container() {
        return container;
    }

    public int burnLeft() {
        return data.get(0) & 0xFFFF;
    }

    public int burnTotal() {
        return data.get(1) & 0xFFFF;
    }

    public int energy() {
        return (data.get(2) & 0xFFFF) | (data.get(3) & 0xFFFF) << 16;
    }

    public int water() {
        return data.get(4);
    }

    public int temperature() {
        return data.get(5);
    }

    public int rate() {
        return data.get(6);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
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
        int size = StirlingBlockEntity.SIZE;
        if (index < size) {
            if (!moveItemStackTo(stack, size, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            int target = stack.is(Items.WATER_BUCKET) ? 1
                    : stack.getCapability(ForgeCapabilities.ENERGY).isPresent() ? 2
                    : StirlingBlockEntity.isFuel(stack) ? 0 : -1;
            if (target < 0 || !moveItemStackTo(stack, target, target + 1, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }
}
