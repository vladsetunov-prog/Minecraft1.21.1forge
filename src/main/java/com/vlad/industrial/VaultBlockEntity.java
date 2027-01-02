package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * Every part is a view of the master's slots, so pipes and hoppers may connect anywhere on the vault.
 */
public class VaultBlockEntity extends BlockEntity implements Container, MenuProvider, GeoBlockEntity {
    public static final int SLOTS = 288, CAPACITY = 10_000;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public VaultBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.VAULT_ENTITY.get(), pos, state);
    }

    private VaultBlockEntity master() {
        if (level != null && getBlockState().getBlock() instanceof VaultBlock block
                && level.getBlockEntity(block.masterPos(worldPosition, getBlockState())) instanceof VaultBlockEntity m) {
            return m;
        }
        return this;
    }

    private static int count(NonNullList<ItemStack> list) {
        int total = 0;
        for (ItemStack stack : list) {
            total += stack.getCount();
        }
        return total;
    }

    @Override
    public int getContainerSize() {
        return SLOTS;
    }

    @Override
    public boolean isEmpty() {
        return master().items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return master().items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        VaultBlockEntity vault = master();
        ItemStack stack = vault.items.get(slot).split(amount);
        vault.setChanged();
        return stack;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        VaultBlockEntity vault = master();
        ItemStack stack = vault.items.get(slot);
        vault.items.set(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        VaultBlockEntity vault = master();
        vault.items.set(slot, stack);
        vault.setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return count(master().items) < CAPACITY;
    }

    @Override
    public boolean stillValid(Player player) {
        return !isRemoved() && player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                worldPosition.getZ() + 0.5) <= 100;
    }

    @Override
    public void clearContent() {
        master().items.clear();
    }

    public void dropItems() {
        Containers.dropContents(level, worldPosition, items);
        items.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (int i = 0; i < SLOTS; i++) {
            if (!items.get(i).isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putInt("Slot", i);
                list.add(items.get(i).save(registries, entry));
            }
        }
        tag.put("Vault", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        ListTag list = tag.getList("Vault", 10);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            int slot = entry.getInt("Slot");
            if (slot >= 0 && slot < SLOTS) {
                items.set(slot, ItemStack.parseOptional(registries, entry));
            }
        }
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(7, 4, 7);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrial.vault");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new VaultMenu(id, inventory, this);
    }
}
