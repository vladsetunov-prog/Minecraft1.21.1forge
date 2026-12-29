package com.vlad.industrial;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Removes soot from the clicked face. */
public class ScraperItem extends Item {
    public ScraperItem() {
        super(new Item.Properties().durability(256));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null) {
            return InteractionResult.PASS;
        }
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (!level.mayInteract(context.getPlayer(), pos) || !SootData.get(level).scrape(pos, face)) {
            return InteractionResult.PASS;
        }
        level.playSound(null, pos, SoundEvents.AXE_SCRAPE, SoundSource.BLOCKS, 1.0F, 1.0F);
        var at = context.getClickLocation();
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 8, 0.15, 0.15, 0.15, 0.01);
        context.getItemInHand().hurtAndBreak(1, context.getPlayer(),
                LivingEntity.getSlotForHand(context.getHand()));
        return InteractionResult.SUCCESS;
    }
}
