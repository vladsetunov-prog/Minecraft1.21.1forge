package com.vlad.industrial;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.tags.TagKey;

/** Between iron (250 uses, +2 damage) and diamond (1561 uses, +3 damage). */
public final class SteelTier implements Tier {
    public static final SteelTier INSTANCE = new SteelTier();

    private SteelTier() {
    }

    @Override
    public int getUses() {
        return 750;
    }

    @Override
    public float getSpeed() {
        return 7.0F;
    }

    @Override
    public float getAttackDamageBonus() {
        return 2.5F;
    }

    @Override
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return BlockTags.INCORRECT_FOR_IRON_TOOL;
    }

    @Override
    public int getEnchantmentValue() {
        return 12;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.of(IndustrialMod.STEEL_INGOT.get());
    }
}
