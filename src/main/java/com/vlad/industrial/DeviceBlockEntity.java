package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

/** Tiny energy buffer of a lamp or a smoke detector. */
public class DeviceBlockEntity extends BlockEntity {
    private static final int CAPACITY = 40;
    /** Smoke level at which the detector goes off. */
    private static final double ALARM_LEVEL = 5;

    private int energy;

    private final IEnergyStorage input = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int taken = Math.max(0, Math.min(amount, CAPACITY - energy));
            if (!simulate) {
                energy += taken;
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

    public DeviceBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.DEVICE_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DeviceBlockEntity device) {
        DeviceBlock block = (DeviceBlock) state.getBlock();
        boolean powered = device.energy >= block.cost();
        if (powered) {
            device.energy -= block.cost();
        }
        BlockState next = state.setValue(DeviceBlock.POWERED, powered);
        if (state.hasProperty(SmokeDetectorBlock.ALARM) && level.getGameTime() % 10 == 0) {
            next = next.setValue(SmokeDetectorBlock.ALARM,
                    powered && SmokeSystem.densityAt((ServerLevel) level, pos) >= ALARM_LEVEL);
        }
        if (!powered && next.hasProperty(SmokeDetectorBlock.ALARM)) {
            next = next.setValue(SmokeDetectorBlock.ALARM, false);
        }
        if (next != state) {
            level.setBlock(pos, next, 3);
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, DeviceBlockEntity device) {
        if (state.hasProperty(SmokeDetectorBlock.ALARM) && state.getValue(SmokeDetectorBlock.ALARM)) {
            DetectorSounds.keepPlaying(device);
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (!remove && capability == ForgeCapabilities.ENERGY
                && (side == null || ((DeviceBlock) getBlockState().getBlock()).acceptsPower(getBlockState(), side))) {
            return cap.cast();
        }
        return super.getCapability(capability, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        cap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        cap = LazyOptional.of(() -> input);
    }
}
