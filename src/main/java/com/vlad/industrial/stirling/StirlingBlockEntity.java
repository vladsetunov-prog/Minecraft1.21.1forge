package com.vlad.industrial.stirling;

import com.vlad.industrial.CutData;
import com.vlad.industrial.DeviceBlock;
import com.vlad.industrial.IndustrialMod;
import com.vlad.industrial.LinkedBlock;
import com.vlad.industrial.CableBlock;
import com.vlad.industrial.ElectricPortBlock;
import com.vlad.industrial.ExhaustPipeBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class StirlingBlockEntity extends BlockEntity implements MenuProvider, GeoBlockEntity {
    public static final int FUEL = 0, WATER_IN = 1, CHARGE = 2, BUCKET_OUT = 3, SIZE = 4;
    public static final int CAPACITY = 50_000, MAX_OUTPUT = 80, TANK = 4000, MAX_TEMP = 800, AMBIENT = 20;
    private static final int TRANSFER = 200;

    private static final RawAnimation OPEN = RawAnimation.begin().thenPlayAndHold("gui_open");
    private static final RawAnimation CLOSE = RawAnimation.begin().thenPlayAndHold("gui_close");
    private static final RawAnimation BURN = RawAnimation.begin().thenLoop("active_burn");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("fire_idle");
    private static final RawAnimation OFF = RawAnimation.begin().thenLoop("fire_off");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("stirling_run");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final SimpleContainer items = new SimpleContainer(SIZE) {
        @Override
        public void setChanged() {
            super.setChanged();
            StirlingBlockEntity.this.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && player.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5) <= 64;
        }

        @Override
        public void startOpen(Player player) {
            if (!player.isSpectator() && !isRemoved()) {
                openers.incrementOpeners(player, level, worldPosition, getBlockState());
            }
        }

        @Override
        public void stopOpen(Player player) {
            if (!player.isSpectator() && !isRemoved()) {
                openers.decrementOpeners(player, level, worldPosition, getBlockState());
            }
        }
    };

    private final ContainerOpenersCounter openers = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos, SoundEvents.IRON_DOOR_OPEN, SoundSource.BLOCKS, 0.4F, 0.8F);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.4F, 0.8F);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int before, int now) {
            level.blockEvent(pos, state.getBlock(), 1, now);
        }

        @Override
        protected boolean isOwnContainer(Player player) {
            return player.containerMenu instanceof StirlingMenu menu && menu.container() == items;
        }
    };

    private int burnLeft, burnTotal, energy, water, temperature = AMBIENT, rate, coolTick;
    private boolean lit, running, piped;
    private int openCount;
    private boolean everOpened;
    private int clientRunTicks;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> burnLeft;
                case 1 -> burnTotal;
                case 2 -> energy & 0xFFFF;
                case 3 -> energy >>> 16;
                case 4 -> water;
                case 5 -> temperature;
                case 6 -> rate;
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {
        }

        @Override
        public int getCount() {
            return 7;
        }
    };

    private final IEnergyStorage output = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            int taken = Math.max(0, Math.min(amount, Math.min(energy, TRANSFER)));
            if (!simulate && taken > 0) {
                energy -= taken;
                setChanged();
            }
            return taken;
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
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    };

    /** Only the fuel slot, seen by hoppers, item pipes and item handlers at the firebox. */
    private final WorldlyContainer fuelInput = new FuelInput();
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> output);
    private LazyOptional<IItemHandler> itemCap = LazyOptional.of(() -> new InvWrapper(fuelInput));

    private record Receiver(BlockPos pos, Direction side) {
    }

    private List<Receiver> receivers = List.of();

    public StirlingBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.STIRLING_ENTITY.get(), pos, state);
    }

    private final class FuelInput implements WorldlyContainer {
        @Override public int getContainerSize() { return 1; }
        @Override public boolean isEmpty() { return items.getItem(FUEL).isEmpty(); }
        @Override public ItemStack getItem(int slot) { return items.getItem(FUEL); }
        @Override public ItemStack removeItem(int slot, int amount) { return items.removeItem(FUEL, amount); }
        @Override public ItemStack removeItemNoUpdate(int slot) { return items.removeItemNoUpdate(FUEL); }
        @Override public void setItem(int slot, ItemStack stack) { items.setItem(FUEL, stack); }
        @Override public void setChanged() { items.setChanged(); }
        @Override public boolean stillValid(Player player) { return items.stillValid(player); }
        @Override public void clearContent() { items.setItem(FUEL, ItemStack.EMPTY); }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return isFuel(stack); }
        @Override public int[] getSlotsForFace(Direction side) { return new int[]{0}; }
        @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) { return isFuel(stack); }
        @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return !isFuel(stack); }
    }

    public static boolean isFuel(ItemStack stack) {
        return !stack.isEmpty() && ForgeHooks.getBurnTime(stack, RecipeType.SMELTING) > 0;
    }

    public WorldlyContainer fuelInput() {
        return fuelInput;
    }

    public boolean isPiped() {
        return piped;
    }

    public boolean isLit() {
        return lit;
    }

    public void recheckOpeners() {
        if (!isRemoved()) {
            openers.recheckOpeners(level, worldPosition, getBlockState());
        }
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == 1) {
            openCount = param;
            return true;
        }
        return super.triggerEvent(id, param);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, StirlingBlockEntity engine) {
        engine.tickServer(level, pos, state);
    }

    private void tickServer(Level level, BlockPos pos, BlockState state) {
        fillTank(level, pos);
        boolean changed = false;
        if (burnLeft > 0) {
            burnLeft--;
            changed = true;
        }
        if (burnLeft == 0 && energy < CAPACITY) {
            ItemStack fuel = items.getItem(FUEL);
            int time = fuel.isEmpty() ? 0 : ForgeHooks.getBurnTime(fuel, RecipeType.SMELTING);
            if (time > 0) {
                burnLeft = burnTotal = time;
                ItemStack rest = fuel.getCraftingRemainingItem();
                fuel.shrink(1);
                if (fuel.isEmpty()) {
                    items.setItem(FUEL, rest);
                }
                changed = true;
            }
        }

        boolean burning = burnLeft > 0;
        int target = burning ? (water > 0 ? 580 : 760) : AMBIENT;
        if (level.getGameTime() % 2 == 0 && temperature != target) {
            temperature += Integer.signum(target - temperature);
            changed = true;
        }
        int full = water > 0 ? MAX_OUTPUT : MAX_OUTPUT / 2;
        rate = energy >= CAPACITY ? 0 : Math.max(0, Math.min(full, (temperature - 100) * full / 480));
        if (rate > 0) {
            energy = Math.min(CAPACITY, energy + rate);
            if (water > 0 && ++coolTick >= 4) {
                coolTick = 0;
                water--;
            }
            changed = true;
        }

        charge();
        if (level.getGameTime() % 20 == 0) {
            receivers = findReceivers(level, pos, state.getValue(StirlingBlock.FACING));
            Set<BlockPos> parts = new HashSet<>();
            for (int part = 0; part < 12; part++) {
                parts.add(StirlingBlock.partPos(pos, state.getValue(StirlingBlock.FACING), part));
            }
            boolean nowPiped = !ExhaustPipeBlock.exits(level, parts).isEmpty();
            if (piped != nowPiped) {
                piped = nowPiped;
                level.sendBlockUpdated(pos, state, state, 3);
            }
        }
        push(level);

        boolean nowRunning = rate > 0;
        if (lit != burning || running != nowRunning) {
            lit = burning;
            running = nowRunning;
            level.sendBlockUpdated(pos, state, state, 3);
            level.updateNeighborsAt(pos, state.getBlock());
            changed = true;
        }
        if (changed) {
            setChanged();
        }
    }

    private void fillTank(Level level, BlockPos pos) {
        ItemStack in = items.getItem(WATER_IN);
        ItemStack out = items.getItem(BUCKET_OUT);
        if (!in.is(Items.WATER_BUCKET) || water > TANK - 1000
                || !(out.isEmpty() || out.is(Items.BUCKET) && out.getCount() < out.getMaxStackSize())) {
            return;
        }
        water += 1000;
        items.setItem(WATER_IN, ItemStack.EMPTY);
        if (out.isEmpty()) {
            items.setItem(BUCKET_OUT, new ItemStack(Items.BUCKET));
        } else {
            out.grow(1);
        }
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.7F, 1.0F);
        setChanged();
    }

    private void charge() {
        ItemStack stack = items.getItem(CHARGE);
        if (stack.isEmpty() || energy <= 0) {
            return;
        }
        stack.getCapability(ForgeCapabilities.ENERGY).ifPresent(storage -> {
            int moved = storage.receiveEnergy(Math.min(energy, TRANSFER), false);
            if (moved > 0) {
                energy -= moved;
                setChanged();
            }
        });
    }

    /** Machines behind the power socket, directly or through cables. Refreshed once a second. */
    private List<Receiver> findReceivers(Level level, BlockPos master, Direction facing) {
        Direction out = facing.getClockWise();
        List<Receiver> found = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (int dz = 0; dz <= 1; dz++) {
            BlockPos port = StirlingBlock.offset(master, facing, 1, 0, dz);
            BlockPos next = port.relative(out);
            if (!level.isLoaded(next) || CutData.isCut(level, port, out)) {
                continue;
            }
            Block block = level.getBlockState(next).getBlock();
            if (block instanceof CableBlock) {
                if (!CutData.isCut(level, next, out.getOpposite()) && seen.add(next)) {
                    queue.add(next);
                }
            } else {
                found.add(new Receiver(next, out.getOpposite()));
                if (block instanceof ElectricPortBlock && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        while (!queue.isEmpty() && seen.size() <= 256) {
            BlockPos node = queue.poll();
            BlockState here = level.getBlockState(node);
            boolean port = here.getBlock() instanceof ElectricPortBlock;
            for (Direction direction : Direction.values()) {
                BlockPos next = node.relative(direction);
                if (!level.isLoaded(next)) {
                    continue;
                }
                BlockState there = level.getBlockState(next);
                if (port) {
                    // A port passes power to everything it touches.
                    if (there.getBlock() instanceof CableBlock) {
                        if (there.getValue(LinkedBlock.LINKS.get(direction.getOpposite())) != LinkedBlock.Link.NONE
                                && seen.add(next)) {
                            queue.add(next);
                        }
                        continue;
                    }
                } else {
                    LinkedBlock.Link link = here.getValue(LinkedBlock.LINKS.get(direction));
                    if (link == LinkedBlock.Link.NONE) {
                        continue;
                    }
                    if (link == LinkedBlock.Link.PIPE) {
                        if (there.getBlock() instanceof CableBlock && seen.add(next)) {
                            queue.add(next);
                        }
                        continue;
                    }
                }
                if (there.getBlock() instanceof StirlingBlock) {
                    continue;
                }
                if (there.getBlock() instanceof ElectricPortBlock) {
                    if (seen.add(next)) {
                        queue.add(next);
                        found.add(new Receiver(next, direction.getOpposite()));
                    }
                } else {
                    found.add(new Receiver(next, direction.getOpposite()));
                }
            }
        }
        // Lamps and detectors need very little, so they are served before batteries and machines.
        found.sort(Comparator.comparing(
                receiver -> !(level.getBlockState(receiver.pos()).getBlock() instanceof DeviceBlock)));
        return found;
    }

    private void push(Level level) {
        int budget = Math.min(energy, TRANSFER);
        for (Receiver receiver : receivers) {
            if (budget <= 0) {
                return;
            }
            if (!level.isLoaded(receiver.pos())) {
                continue;
            }
            BlockEntity entity = level.getBlockEntity(receiver.pos());
            if (entity == null || entity instanceof StirlingBlockEntity) {
                continue;
            }
            IEnergyStorage storage = entity.getCapability(ForgeCapabilities.ENERGY, receiver.side()).orElse(null);
            if (storage != null && storage.canReceive()) {
                int moved = storage.receiveEnergy(budget, false);
                budget -= moved;
                energy -= moved;
                setChanged();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, StirlingBlockEntity engine) {
        if (engine.running) {
            // The sound is one 1.6 s cycle of the stirling_run animation.
            if (engine.clientRunTicks++ % 32 == 0) {
                level.playLocalSound(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5,
                        IndustrialMod.STIRLING_SOUND.get(), SoundSource.BLOCKS, 0.5F, 1.0F, false);
            }
        } else {
            engine.clientRunTicks = 0;
        }
        if (engine.lit && !engine.piped && level.random.nextInt(3) == 0) {
            // Smoke from the stack: model point (-20, 31, 12.5).
            Direction facing = state.getValue(StirlingBlock.FACING);
            Direction right = facing.getClockWise();
            Direction back = facing.getOpposite();
            double x = pos.getX() + 0.5 + back.getStepX() * (0.5 + 12.5 / 16) - right.getStepX() * 1.25;
            double z = pos.getZ() + 0.5 + back.getStepZ() * (0.5 + 12.5 / 16) - right.getStepZ() * 1.25;
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, pos.getY() + 2.0, z, 0, 0.05, 0);
        }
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
        tag.putInt("BurnLeft", burnLeft);
        tag.putInt("BurnTotal", burnTotal);
        tag.putInt("Energy", energy);
        tag.putInt("Water", water);
        tag.putInt("Temperature", temperature);
        tag.putBoolean("Lit", lit);
        tag.putBoolean("Running", running);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Items")) {
            NonNullList<ItemStack> list = NonNullList.withSize(SIZE, ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, list, registries);
            for (int i = 0; i < SIZE; i++) {
                items.getItems().set(i, list.get(i));
            }
        }
        burnLeft = tag.getInt("BurnLeft");
        burnTotal = tag.getInt("BurnTotal");
        energy = tag.getInt("Energy");
        water = tag.getInt("Water");
        temperature = tag.contains("Temperature") ? tag.getInt("Temperature") : AMBIENT;
        lit = tag.getBoolean("Lit");
        running = tag.getBoolean("Running");
        piped = tag.getBoolean("Piped");
        if (tag.contains("Open")) {
            openCount = tag.getInt("Open");
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Lit", lit);
        tag.putBoolean("Running", running);
        tag.putBoolean("Piped", piped);
        tag.putInt("Open", openers.getOpenerCount());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        BlockState state = getBlockState();
        if (!remove && level != null && capability == ForgeCapabilities.ENERGY && side != null
                && StirlingBlock.isPowerPort(state, side)) {
            if (level != null && CutData.isCut(level, worldPosition, side)) {
                return LazyOptional.empty();
            }
            StirlingBlockEntity master = StirlingBlock.master(level, worldPosition, state);
            return master == null ? LazyOptional.empty() : master.energyCap.cast();
        }
        if (!remove && capability == ForgeCapabilities.ITEM_HANDLER
                && state.getValue(StirlingBlock.PART) == StirlingBlock.FIREBOX && level != null) {
            StirlingBlockEntity master = StirlingBlock.master(level, worldPosition, state);
            return master == null ? LazyOptional.empty() : master.itemCap.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        itemCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> output);
        itemCap = LazyOptional.of(() -> new InvWrapper(fuelInput));
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2, 2, 2);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.industrial.stirling_engine");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new StirlingMenu(id, inventory, items, data);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "door", 0, animation -> {
            if (openCount > 0) {
                everOpened = true;
                return animation.setAndContinue(OPEN);
            }
            return everOpened ? animation.setAndContinue(CLOSE) : PlayState.STOP;
        }));
        controllers.add(new AnimationController<>(this, "fire", 5,
                animation -> animation.setAndContinue(lit ? (running ? BURN : IDLE) : OFF)));
        controllers.add(new AnimationController<>(this, "engine", 5,
                animation -> running ? animation.setAndContinue(RUN) : PlayState.STOP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
