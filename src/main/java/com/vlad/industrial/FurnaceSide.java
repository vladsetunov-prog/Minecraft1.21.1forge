package com.vlad.industrial;

import net.minecraft.core.Direction;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What a hopper sees when it touches the furnace: either the fuel slots or the output slot. */
public class FurnaceSide implements WorldlyContainer {
    private final FurnaceBlockEntity furnace;
    private final boolean fuel;

    public FurnaceSide(FurnaceBlockEntity furnace, boolean fuel) {
        this.furnace = furnace;
        this.fuel = fuel;
    }

    @Override
    public int[] getSlotsForFace(Direction face) {
        return fuel
                ? new int[]{FurnaceBlockEntity.FUEL, FurnaceBlockEntity.RESERVE}
                : new int[]{FurnaceBlockEntity.OUTPUT};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction face) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction face) {
        return !fuel && slot == FurnaceBlockEntity.OUTPUT;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return fuel && (slot == FurnaceBlockEntity.FUEL || slot == FurnaceBlockEntity.RESERVE)
                && FurnaceBlockEntity.isFuel(stack);
    }

    @Override
    public int getContainerSize() {
        return furnace.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        return furnace.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return furnace.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return furnace.removeItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return furnace.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        furnace.setItem(slot, stack);
    }

    @Override
    public void setChanged() {
        furnace.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return furnace.stillValid(player);
    }

    @Override
    public void clearContent() {
        furnace.clearContent();
    }
}
