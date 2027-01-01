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

public class AssemblerMenu extends AbstractContainerMenu {
    private final Container container;
    private final ContainerData data;
    /** Null on the client. */
    private final AssemblerBlockEntity machine;

    public AssemblerMenu(int id, Inventory inventory) {
        this(id, inventory, new SimpleContainer(AssemblerBlockEntity.SIZE), new SimpleContainerData(6), null);
    }

    AssemblerMenu(int id, Inventory inventory, Container container, ContainerData data, AssemblerBlockEntity machine) {
        super(IndustrialMod.ASSEMBLER_MENU.get(), id);
        this.container = container;
        this.data = data;
        this.machine = machine;
        for (int i = 0; i < AssemblerBlockEntity.INPUTS; i++) {
            addSlot(new Slot(container, i, 117 + i * 18, 135));
        }
        addSlot(new Slot(container, AssemblerBlockEntity.OUTPUT, 258, 101) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        });
        addSlot(new Slot(container, AssemblerBlockEntity.UPGRADE, 286, 101) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(Items.REDSTONE_BLOCK);
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 117 + col * 18, 158 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 117 + col * 18, 214));
        }
        addDataSlots(data);
    }

    public int energy() {
        return (data.get(0) & 0xFFFF) | (data.get(1) & 0xFFFF) << 16;
    }

    public int progress() {
        return data.get(2);
    }

    public int selected() {
        return data.get(3);
    }

    public boolean ordered() {
        return data.get(4) != 0;
    }

    public boolean repeat() {
        return data.get(5) != 0;
    }

    public boolean fast() {
        return container.getItem(AssemblerBlockEntity.UPGRADE).is(Items.REDSTONE_BLOCK);
    }

    public int have(AssemblingRecipe.Cost cost) {
        int count = 0;
        for (int i = 0; i < AssemblerBlockEntity.INPUTS; i++) {
            if (cost.ingredient().test(container.getItem(i))) {
                count += container.getItem(i).getCount();
            }
        }
        return count;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return machine != null && machine.press(id);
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
        boolean moved = index < AssemblerBlockEntity.SIZE
                ? moveItemStackTo(stack, AssemblerBlockEntity.SIZE, slots.size(), true)
                : moveItemStackTo(stack, 0, AssemblerBlockEntity.INPUTS, false);
        if (!moved) {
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
