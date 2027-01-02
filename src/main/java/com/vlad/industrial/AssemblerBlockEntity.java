package com.vlad.industrial;

import net.minecraft.world.WorldlyContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

public class AssemblerBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity, WorldlyContainer {
    public static final int INPUTS = 6, OUTPUT = 6, UPGRADE = 7, SIZE = 8, CAPACITY = 40_000;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final SimpleContainer items = new SimpleContainer(SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            AssemblerBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5) <= 81;
        }
    };
    private int energy, progress;
    private String selected = "";
    /** The player pressed Print. */
    private boolean ordered;
    private boolean working;
    private int idle;
    /** Finished items so far: the client plays its finale when this grows. */
    private int done;
    private int syncedProgress, sinceSync;
    private float rate;

    /** Client side picture of the machine, filled from the update tag. */
    private int seenDone = -1;
    private long syncTime, doneTime = -1000;
    private String doneId = "";
    private boolean chime;
    /** Keeps printing while there is material. */
    private boolean repeat = true;

    private final IEnergyStorage input = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int taken = Math.max(0, Math.min(Math.min(amount, 400), CAPACITY - energy));
            if (!simulate && taken > 0) {
                energy += taken;
                setChanged();
            }
            return taken;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    };
    private LazyOptional<IEnergyStorage> cap = LazyOptional.of(() -> input);

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> energy & 0xFFFF;
                case 1 -> energy >>> 16;
                case 2 -> progress;
                case 3 -> level == null ? 0 : index();
                case 4 -> ordered ? 1 : 0;
                case 5 -> repeat ? 1 : 0;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 6;
        }
    };

    public AssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.ASSEMBLER_ENTITY.get(), pos, state);
    }

    /** Button from the screen: 0.. picks a blueprint, 100 prints, 101 cancels, 102 pauses, 103 one or many. */
    boolean press(int id) {
        if (id >= 0 && id < AssemblingRecipe.all(level).size()) {
            String picked = AssemblingRecipe.all(level).get(id).id().toString();
            if (!picked.equals(selected)) {
                selected = picked;
                progress = 0;
                ordered = false;
            }
        } else if (id == 100) {
            ordered = true;
        } else if (id == 101) {
            ordered = false;
            progress = 0;
        } else if (id == 102) {
            ordered = false;
        } else if (id == 103) {
            repeat = !repeat;
        } else {
            return false;
        }
        setChanged();
        sync();
        return true;
    }

    private int index() {
        var all = AssemblingRecipe.all(level);
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id().toString().equals(selected)) {
                return i;
            }
        }
        return 0;
    }

    private AssemblingRecipe plan() {
        var all = AssemblingRecipe.all(level);
        return all.isEmpty() ? null : all.get(index()).value();
    }

    /** Takes the ingredients from copies first, so that overlapping ingredients are counted once. */
    private boolean take(AssemblingRecipe plan, boolean simulate) {
        ItemStack[] stock = new ItemStack[INPUTS];
        for (int i = 0; i < INPUTS; i++) {
            stock[i] = items.getItem(i).copy();
        }
        for (AssemblingRecipe.Cost cost : plan.costs()) {
            int left = cost.count();
            for (int i = 0; i < INPUTS && left > 0; i++) {
                if (cost.ingredient().test(stock[i])) {
                    left -= stock[i].split(left).getCount();
                }
            }
            if (left > 0) {
                return false;
            }
        }
        if (!simulate) {
            for (int i = 0; i < INPUTS; i++) {
                items.setItem(i, stock[i]);
            }
        }
        return true;
    }

    private boolean ready(AssemblingRecipe plan) {
        ItemStack out = items.getItem(OUTPUT);
        boolean room = out.isEmpty() || ItemStack.isSameItemSameComponents(out, plan.result())
                && out.getCount() + plan.result().getCount() <= out.getMaxStackSize();
        return room && take(plan, true);
    }

    /** A redstone block in the upgrade slot: twice the speed for twice the power. */
    private int speed() {
        return items.getItem(UPGRADE).is(Items.REDSTONE_BLOCK) ? 2 : 1;
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, AssemblerBlockEntity machine) {
        AssemblingRecipe plan = machine.plan();
        boolean now = plan != null && machine.ordered && machine.energy >= plan.energyPerTick() * machine.speed()
                && machine.ready(plan);
        if (now) {
            machine.energy -= plan.energyPerTick() * machine.speed();
            machine.progress += machine.speed();
            if (machine.progress >= plan.ticks() && machine.take(plan, false)) {
                ItemStack out = machine.items.getItem(OUTPUT);
                if (out.isEmpty()) {
                    machine.items.setItem(OUTPUT, plan.result().copy());
                } else {
                    out.grow(plan.result().getCount());
                }
                machine.progress = 0;
                machine.done++;
                machine.ordered = machine.repeat;
            }
            machine.setChanged();
        }
        machine.idle = now ? 0 : machine.idle + 1;
        // Stays "working" through short gaps in the power supply.
        boolean changed = now != machine.working && (now || machine.idle > 40);
        if (changed) {
            machine.working = now;
        }
        machine.sinceSync++;
        if (changed || machine.working && machine.sinceSync >= 20 || machine.progress < machine.syncedProgress) {
            machine.sync();
        }
    }

    private void sync() {
        // Progress per tick as it really went, so that a weak power supply does not make the picture jump.
        rate = sinceSync > 0 && progress > syncedProgress ? (progress - syncedProgress) / (float) sinceSync
                : working ? speed() : 0;
        syncedProgress = progress;
        sinceSync = 0;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    /** Client: how far the print is, smoothly between two updates. */
    public float shownProgress(float partialTick) {
        if (!working) {
            return progress;
        }
        float ticks = Math.min(20, level.getGameTime() - syncTime + partialTick);
        return progress + rate * ticks;
    }

    public String shownRecipe() {
        return selected;
    }

    public boolean isPrinting() {
        return working;
    }

    /** Client: ticks since the last item was finished. */
    public float sinceDone(float partialTick) {
        return level.getGameTime() - doneTime + partialTick;
    }

    /** True once after each finished item. */
    boolean takeChime() {
        boolean now = chime;
        chime = false;
        return now;
    }

    public String doneRecipe() {
        return doneId;
    }

    /** Pipes and hoppers: materials of the chosen blueprint go in, products come out. */
    private final IItemHandler automation = new IItemHandler() {
        @Override
        public int getSlots() {
            return OUTPUT + 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return items.getItem(slot);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            ItemStack here = items.getItem(slot);
            if (!here.isEmpty() && !ItemStack.isSameItemSameComponents(here, stack)) {
                return stack;
            }
            int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - here.getCount());
            if (moved <= 0) {
                return stack;
            }
            if (!simulate) {
                items.setItem(slot, stack.copyWithCount(here.getCount() + moved));
            }
            return stack.copyWithCount(stack.getCount() - moved);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != OUTPUT) {
                return ItemStack.EMPTY;
            }
            ItemStack here = items.getItem(slot);
            return simulate ? here.copyWithCount(Math.min(amount, here.getCount())) : items.removeItem(slot, amount);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            AssemblingRecipe plan = level == null ? null : plan();
            return slot < INPUTS && plan != null && plan.costs().stream().anyMatch(c -> c.ingredient().test(stack));
        }
    };
    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> automation);

    private AssemblerBlockEntity master() {
        if (level != null && getBlockState().getBlock() instanceof MultiBlock block
                && level.getBlockEntity(block.masterPos(worldPosition, getBlockState())) instanceof AssemblerBlockEntity m) {
            return m;
        }
        return this;
    }

    @Override
    public int getContainerSize() {
        return OUTPUT + 1;
    }

    @Override
    public boolean isEmpty() {
        return master().items.isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return master().items.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return master().items.removeItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return master().items.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        master().items.setItem(slot, stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return master().items.stillValid(player);
    }

    @Override
    public void clearContent() {
        master().items.clearContent();
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return new int[]{0, 1, 2, 3, 4, 5, OUTPUT};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        AssemblerBlockEntity machine = master();
        AssemblingRecipe plan = level == null ? null : machine.plan();
        return slot < INPUTS && plan != null && plan.costs().stream().anyMatch(c -> c.ingredient().test(stack));
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return slot == OUTPUT;
    }

    public void dropItems() {
        Containers.dropContents(level, worldPosition, items);
        items.clearContent();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        NonNullList<ItemStack> list = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        for (int i = 0; i < SIZE; i++) {
            list.set(i, items.getItem(i));
        }
        ContainerHelper.saveAllItems(tag, list, registries);
        tag.putInt("Energy", energy);
        tag.putInt("Progress", progress);
        tag.putString("Selected", selected);
        tag.putBoolean("Repeat", repeat);
        tag.putBoolean("Ordered", ordered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) {
            NonNullList<ItemStack> list = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, list, registries);
            for (int i = 0; i < SIZE; i++) {
                items.setItem(i, list.get(i));
            }
        }
        energy = tag.getInt("Energy");
        progress = tag.getInt("Progress");
        selected = tag.getString("Selected");
        repeat = !tag.contains("Repeat") || tag.getBoolean("Repeat");
        ordered = tag.getBoolean("Ordered");
        working = tag.getBoolean("Working");
        if (tag.contains("Done")) {
            rate = tag.getFloat("Rate");
            int now = tag.getInt("Done");
            if (level != null) {
                syncTime = level.getGameTime();
                if (seenDone >= 0 && now > seenDone) {
                    doneTime = syncTime;
                    doneId = selected;
                    chime = true;
                }
            }
            seenDone = now;
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Working", working);
        // Before the first click nothing is stored, but the first blueprint is the one being printed.
        var all = level == null ? java.util.List.<net.minecraft.world.item.crafting.RecipeHolder<AssemblingRecipe>>of()
                : AssemblingRecipe.all(level);
        tag.putString("Selected", all.isEmpty() ? selected : all.get(index()).id().toString());
        tag.putInt("Progress", progress);
        tag.putInt("Done", done);
        tag.putFloat("Rate", rate);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (!remove && level != null
                && (capability == ForgeCapabilities.ENERGY || capability == ForgeCapabilities.ITEM_HANDLER)) {
            BlockState state = getBlockState();
            BlockPos master = ((MultiBlock) state.getBlock()).masterPos(worldPosition, state);
            if (level.getBlockEntity(master) instanceof AssemblerBlockEntity machine) {
                return capability == ForgeCapabilities.ENERGY ? machine.cap.cast() : machine.itemCap.cast();
            }
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        cap.invalidate();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        cap = LazyOptional.of(() -> input);
        itemCap = LazyOptional.of(() -> automation);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // The moving parts are drawn by AssemblerRenderer, from the real progress.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrial.assembler");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new AssemblerMenu(id, inventory, items, data, this);
    }
}
