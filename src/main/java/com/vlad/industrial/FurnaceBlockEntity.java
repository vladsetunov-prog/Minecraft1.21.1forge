package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class FurnaceBlockEntity extends BaseContainerBlockEntity {
    public static final int FUEL = 0;
    public static final int RESERVE = 1;
    public static final int INPUT = 2;
    public static final int OUTPUT = 3;
    public static final int SIZE = 4;
    public static final int COOK_TIME = 200;
    public static final int FUEL_TIME = 1600;
    private static final int BURN_SOUND_TICKS = 155;

    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
    private int burnTime;
    private int progress;
    private int soundTimer;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == 0 ? burnTime : progress;
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                burnTime = value;
            } else {
                progress = value;
            }
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public FurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.FURNACE_ENTITY.get(), pos, state);
    }

    public static boolean isFuel(ItemStack stack) {
        return stack.is(Items.COAL) || stack.is(Items.CHARCOAL);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FurnaceBlockEntity furnace) {
        if (!level.isLoaded(pos.offset(-1, 0, -1)) || !level.isLoaded(pos.offset(1, 0, 1))) {
            return;
        }
        if (!FurnaceStructure.matches(level, pos.below(), true)) {
            level.setBlock(pos, IndustrialMod.FIRE_BRICK_BLOCK.get().defaultBlockState(), 3);
            return;
        }
        if (SmokeSystem.airless((net.minecraft.server.level.ServerLevel) level, pos)) {
            updateLights(level, pos, false);
            return;
        }
        boolean changed = furnace.refillFuel();
        ItemStack output = furnace.items.get(OUTPUT);
        boolean canSmelt = furnace.items.get(INPUT).is(Items.IRON_INGOT)
                && (output.isEmpty() || output.is(IndustrialMod.STEEL_INGOT.get()) && output.getCount() < output.getMaxStackSize());

        if (furnace.burnTime > 0) {
            furnace.burnTime--;
            changed = true;
        }
        if (furnace.burnTime == 0 && canSmelt && isFuel(furnace.items.get(FUEL))) {
            furnace.items.get(FUEL).shrink(1);
            furnace.burnTime = FUEL_TIME;
            changed = true;
        }

        if (canSmelt && furnace.burnTime > 0) {
            furnace.progress++;
            changed = true;
            if (furnace.progress >= COOK_TIME) {
                furnace.progress = 0;
                furnace.items.get(INPUT).shrink(1);
                if (output.isEmpty()) {
                    furnace.items.set(OUTPUT, new ItemStack(IndustrialMod.STEEL_INGOT.get()));
                } else {
                    output.grow(1);
                }
            }
        } else if (furnace.progress != 0) {
            furnace.progress = 0;
            changed = true;
        }

        boolean lit = furnace.burnTime > 0;
        furnace.updateLit(level, pos, lit);
        updateLights(level, pos, lit);
        if (lit) {
            if (furnace.soundTimer <= 0) {
                level.playSound(null, pos.below(), IndustrialMod.FURNACE_BURN_SOUND.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
                furnace.soundTimer = BURN_SOUND_TICKS;
            }
            furnace.soundTimer--;
        } else {
            furnace.soundTimer = 0;
        }
        if (changed) {
            furnace.setChanged();
        }
    }

    /**
     * A block that emits light loses smooth lighting and looks different from the bricks around it,
     * so the light comes from invisible light blocks placed in front of the controllers.
     */
    public static void updateLights(Level level, BlockPos chimney, boolean lit) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos front = chimney.below().relative(side, 2);
            if (!level.isLoaded(front)) {
                continue;
            }
            BlockState state = level.getBlockState(front);
            if (lit && state.isAir()) {
                level.setBlock(front, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 13), 3);
            } else if (!lit && state.is(Blocks.LIGHT)) {
                level.setBlock(front, Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    private boolean refillFuel() {
        ItemStack fuel = items.get(FUEL);
        ItemStack reserve = items.get(RESERVE);
        if (reserve.isEmpty()) {
            return false;
        }
        if (fuel.isEmpty()) {
            items.set(FUEL, reserve);
            items.set(RESERVE, ItemStack.EMPTY);
            return true;
        }
        int moved = Math.min(reserve.getCount(), fuel.getMaxStackSize() - fuel.getCount());
        if (moved > 0 && ItemStack.isSameItemSameComponents(fuel, reserve)) {
            fuel.grow(moved);
            reserve.shrink(moved);
            return true;
        }
        return false;
    }

    private void updateLit(Level level, BlockPos pos, boolean lit) {
        setLit(level, pos, lit);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            setLit(level, pos.below().relative(side), lit);
        }
    }

    private static void setLit(Level level, BlockPos pos, boolean lit) {
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) != lit) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, lit), 3);
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, FurnaceBlockEntity furnace) {
        if (state.getValue(BlockStateProperties.LIT) && level.random.nextFloat() < 0.11F
                && !ExhaustPipeBlock.attachedTo(level, pos.below())) {
            for (int i = 0; i < level.random.nextInt(2) + 2; i++) {
                CampfireBlock.makeParticles(level, pos, false, false);
            }
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        // Automation only: the GUI slots have their own checks.
        return slot == INPUT && stack.is(Items.IRON_INGOT);
    }

    @Override
    public boolean canTakeItem(Container target, int slot, ItemStack stack) {
        return slot == OUTPUT;
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> newItems) {
        items = newItems;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.industrial.blast_furnace");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new FurnaceMenu(id, inventory, this, data);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putInt("BurnTime", burnTime);
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        burnTime = tag.getInt("BurnTime");
        progress = tag.getInt("Progress");
    }
}
