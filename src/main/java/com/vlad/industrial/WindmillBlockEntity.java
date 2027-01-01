package com.vlad.industrial;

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
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.world.level.levelgen.Heightmap;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

public class WindmillBlockEntity extends BlockEntity implements GeoBlockEntity {
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private List<PowerNetwork.Receiver> receivers = List.of();
    private boolean spinning;

    public WindmillBlockEntity(BlockPos pos, BlockState state) {
        super(IndustrialMod.WINDMILL_ENTITY.get(), pos, state);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, WindmillBlockEntity mill) {
        if (level.getGameTime() % 20 == 0) {
            BlockPos top = pos.above(WindmillBlock.HEIGHT - 1);
            boolean now = level.getBlockState(pos.below()).getBlock() instanceof ElectricPortBlock
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= top.getY() + 1;
            // Cables may touch any side of the base.
            Set<BlockPos> base = new HashSet<>();
            for (BlockPos part : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
                base.add(part.immutable());
            }
            mill.receivers = now ? PowerNetwork.find(level, base) : List.of();
            if (now != mill.spinning) {
                mill.spinning = now;
                level.sendBlockUpdated(pos, state, state, 3);
            }
        }
        if (mill.spinning) {
            // Nothing is stored: what nobody takes is lost, like wind.
            PowerNetwork.push(level, mill.receivers, level.isThundering() ? 60 : level.isRaining() ? 45 : 30);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        spinning = tag.getBoolean("Spinning");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Spinning", spinning);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(7, 0, 7).expandTowards(0, 20, 0);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "rotor", 10,
                animation -> spinning ? animation.setAndContinue(SPIN) : PlayState.STOP));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
