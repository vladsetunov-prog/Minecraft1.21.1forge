package com.vlad.industrial;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Cuffed villagers can be led on a lead and do not trade. Sneak with an empty hand takes the cuffs off.
 */
@Mod.EventBusSubscriber(modid = IndustrialMod.MODID)
public final class Handcuffs {
    private static final String CUFFED = "IndustrialCuffed";

    private Handcuffs() {
    }

    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getTarget() instanceof AbstractVillager villager)) {
            return;
        }
        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        boolean server = !player.level().isClientSide;
        boolean cuffed = villager.getPersistentData().getBoolean(CUFFED);
        if (!cuffed && !stack.is(IndustrialMod.HANDCUFFS.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(!server));
        if (!server || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!cuffed) {
            villager.getPersistentData().putBoolean(CUFFED, true);
            stack.consume(1, player);
            click(villager);
        } else if (villager.isLeashed() && villager.getLeashHolder() == player) {
            villager.dropLeash(true, !player.isCreative());
        } else if (stack.is(Items.LEAD) && !villager.isLeashed()) {
            villager.setLeashedTo(player, true);
            stack.consume(1, player);
        } else if (stack.isEmpty() && player.isShiftKeyDown()) {
            villager.getPersistentData().remove(CUFFED);
            if (villager.isLeashed()) {
                villager.dropLeash(true, true);
            }
            player.getInventory().placeItemBackInInventory(new ItemStack(IndustrialMod.HANDCUFFS.get()));
            click(villager);
        }
    }

    private static void click(AbstractVillager villager) {
        villager.level().playSound(null, villager.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                SoundSource.NEUTRAL, 1.0F, 1.0F);
    }
}
