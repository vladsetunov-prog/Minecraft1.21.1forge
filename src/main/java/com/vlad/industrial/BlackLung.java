package com.vlad.industrial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

/** Coal dust collects in the lungs. Stored on the player, so death clears it. */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID)
public final class BlackLung {
    private static final String DUST = "IndustrialCoalDust", LEFT = "IndustrialLungTimer";
    private static final int STAGE_1 = 32, STAGE_2 = 96, STAGE_3 = 192;
    private static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "black_lung"));
    private static int ticks;

    private BlackLung() {
    }

    private static boolean protectedBy(ServerPlayer player) {
        var head = player.getItemBySlot(EquipmentSlot.HEAD).getItem();
        return player.isCreative() || player.isSpectator() || head instanceof GasMaskItem
                || head instanceof MinerMaskItem;
    }

    /** Breathing the dust of a closed room. A mask keeps it out. */
    static void inhale(ServerPlayer player) {
        if (!protectedBy(player)) {
            CompoundTag data = player.getPersistentData();
            data.putInt(DUST, data.getInt(DUST) + 1);
        }
    }

    @SubscribeEvent
    public static void onMine(BlockEvent.BreakEvent event) {
        BlockState state = event.getState();
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(state.is(BlockTags.COAL_ORES) || state.is(Blocks.COAL_BLOCK))) {
            return;
        }
        BlockPos pos = event.getPos();
        level.sendParticles(new DustParticleOptions(new Vector3f(0.05F, 0.05F, 0.05F), 1.8F),
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.6, 0.6, 0.6, 0);
        SmokeSystem.addDust(level, pos, 25);
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().distSqr(pos) <= 16 && !protectedBy(player)) {
                CompoundTag data = player.getPersistentData();
                data.putInt(DUST, data.getInt(DUST) + 1);
            }
        }
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) {
            CompoundTag old = event.getOriginal().getPersistentData();
            event.getEntity().getPersistentData().putInt(DUST, old.getInt(DUST));
            event.getEntity().getPersistentData().putInt(LEFT, old.getInt(LEFT));
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ServerTickEvent.Post event) {
        if (++ticks % 20 != 0) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            suffer(player);
        }
    }

    private static void suffer(ServerPlayer player) {
        CompoundTag data = player.getPersistentData();
        int dust = data.getInt(DUST);
        if (dust < STAGE_1 || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (level.random.nextInt(8) == 0) {
            level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), IndustrialMod.COUGH_SOUND.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
        }
        if (dust < STAGE_2) {
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0, false, false, true));
        if (dust < STAGE_3) {
            return;
        }
        int left = data.getInt(LEFT);
        if (left <= 0) {
            // Five to ten minutes, in seconds.
            left = 300 + level.random.nextInt(301);
            player.displayClientMessage(Component.translatable("message.industrial.lung_final"), false);
        }
        if (left % 40 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0, false, false, true));
            level.playSound(null, player.getX(), player.getEyeY(), player.getZ(), IndustrialMod.VOMIT_SOUND.get(),
                    SoundSource.PLAYERS, 1.0F, 1.0F);
            var look = player.getLookAngle();
            level.sendParticles(new DustParticleOptions(new Vector3f(0.55F, 0.02F, 0.02F), 1.3F),
                    player.getX() + look.x * 0.5, player.getEyeY() - 0.25, player.getZ() + look.z * 0.5,
                    45, 0.12, 0.2, 0.12, 0);
        }
        data.putInt(LEFT, --left);
        if (left <= 0) {
            player.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(DAMAGE)), Float.MAX_VALUE);
        }
    }
}
