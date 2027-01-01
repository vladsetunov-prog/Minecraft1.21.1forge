package com.vlad.industrial.jei;

import com.vlad.industrial.FurnaceScreen;
import com.vlad.industrial.IndustrialMod;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;

@JeiPlugin
public class IndustrialJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(IndustrialMod.MODID, "jei");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new BlastFurnaceCategory(registration.getJeiHelpers().getGuiHelper()),
                new AssemblingCategory(registration.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(BlastFurnaceCategory.TYPE, List.of(new SteelRecipe()));
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level != null) {
            registration.addRecipes(AssemblingCategory.TYPE, com.vlad.industrial.AssemblingRecipe.all(level).stream()
                    .map(holder -> holder.value()).toList());
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(IndustrialMod.FIRE_BRICK_BLOCK_ITEM.get()), BlastFurnaceCategory.TYPE);
        registration.addRecipeCatalyst(new ItemStack(IndustrialMod.ASSEMBLER_ITEM.get()), AssemblingCategory.TYPE);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(FurnaceScreen.class, 90, 34, 22, 16, BlastFurnaceCategory.TYPE);
        registration.addRecipeClickArea(com.vlad.industrial.AssemblerScreen.class, 116, 99, 80, 8, AssemblingCategory.TYPE);
    }
}
