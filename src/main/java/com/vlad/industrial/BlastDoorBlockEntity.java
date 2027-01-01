package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import software.bernie.geckolib.animatable.GeoBlockEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class BlastDoorBlockEntity extends BlockEntity implements GeoBlockEntity {
    /** Ticks from the click to the slam at 4.3 s of the sound. */
    private static final int MOVE_TICKS = 86;
    private static final int SHAKE_EVENT = 2;

    private static final RawAnimation OPENING = RawAnimation.begin().thenPlayAndHold("open");
    private static final RawAnimation CLOSING = RawAnimation.begin().thenPlayAndHold("close");
    private static final RawAnimation OPENED = RawAnimation.begin().thenLoop("opened");
    private static final RawAnimation CLOSED = RawAnimation.begin().thenLoop("closed");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    /** Where the door is, or is going. */
    private boolean target;
    private int moving;

    public BlastDoorBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.BLAST_DOOR_ENTITY.get(), pos, state);
    }

    void toggle() {
        if (moving == 0) {
            start(!target);
        }
    }

    private void start(boolean open) {
        target = open;
        boolean small = ((BlastDoorBlock) getBlockState().getBlock()).width == 1;
        moving = small ? 48 : MOVE_TICKS;
        level.playSound(null, worldPosition.above(), (small ? IndustrialMod.SMALL_DOOR_SOUND : IndustrialMod.BLAST_DOOR_SOUND).get(),
                SoundSource.BLOCKS,
                1.2F, 1.0F);
        sync();
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, BlastDoorBlockEntity door) {
        if (door.moving == 0 || --door.moving > 0) {
            return;
        }
        // Never shut on somebody standing in the doorway: open again.
        if (!door.target && door.occupied()) {
            door.start(true);
            return;
        }
        Direction facing = state.getValue(BlastDoorBlock.FACING);
        BlastDoorBlock block = (BlastDoorBlock) state.getBlock();
        for (int part = 0; part < block.parts(); part++) {
            BlockPos at = block.partPos(pos, facing, part);
            BlockState here = level.getBlockState(at);
            if (here.is(state.getBlock())) {
                level.setBlock(at, here.setValue(BlastDoorBlock.OPEN, door.target), 18);
            }
        }
        if (!door.target) {
            level.blockEvent(pos, state.getBlock(), SHAKE_EVENT, 0);
        }
        door.sync();
    }

    private boolean occupied() {
        Direction facing = getBlockState().getValue(BlastDoorBlock.FACING);
        BlastDoorBlock block = (BlastDoorBlock) getBlockState().getBlock();
        AABB doorway = new AABB(block.partPos(worldPosition, facing, 0))
                .minmax(new AABB(block.partPos(worldPosition, facing, block.parts() - 1)));
        double inset = 0.125;
        doorway = facing.getAxis() == Direction.Axis.Z ? doorway.deflate(0.25, 0, inset) : doorway.deflate(inset, 0, 0.25);
        return !level.getEntitiesOfClass(LivingEntity.class, doorway, e -> !e.isSpectator()).isEmpty();
    }

    @Override
    public boolean triggerEvent(int id, int param) {
        if (id == SHAKE_EVENT) {
            if (level != null && level.isClientSide && ((BlastDoorBlock) getBlockState().getBlock()).width == 3) {
                DoorShake.start(worldPosition.above());
            }
            return true;
        }
        return super.triggerEvent(id, param);
    }

    private void sync() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("Target", target);
        tag.putInt("Moving", moving);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        target = tag.getBoolean("Target");
        moving = tag.getInt("Moving");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(4, 3, 4);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "door", 0, animation -> animation.setAndContinue(
                moving > 0 ? (target ? OPENING : CLOSING) : (target ? OPENED : CLOSED))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
