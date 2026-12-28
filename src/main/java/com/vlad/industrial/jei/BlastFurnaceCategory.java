package com.vlad.industrial.jei;

import com.vlad.industrial.FurnaceBlockEntity;
import com.vlad.industrial.IndustrialMod;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;

public class BlastFurnaceCategory implements IRecipeCategory<SteelRecipe> {
    public static final RecipeType<SteelRecipe> TYPE =
            RecipeType.create(IndustrialMod.MODID, "blast_furnace", SteelRecipe.class);

    private final IDrawable icon;

    public BlastFurnaceCategory(IGuiHelper helper) {
        icon = helper.createDrawableItemStack(new ItemStack(IndustrialMod.FIRE_BRICK_BLOCK_ITEM.get()));
    }

    @Override
    public RecipeType<SteelRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("container.industrial.blast_furnace");
    }

    @Override
    public int getWidth() {
        return 110;
    }

    @Override
    public int getHeight() {
        return 56;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, SteelRecipe recipe, IFocusGroup focuses) {
        builder.addSlot(RecipeIngredientRole.INPUT, 12, 6).addIngredients(Ingredient.of(Items.IRON_INGOT));
        builder.addSlot(RecipeIngredientRole.INPUT, 12, 30).addIngredients(Ingredient.of(Items.COAL, Items.CHARCOAL));
        builder.addSlot(RecipeIngredientRole.OUTPUT, 82, 18)
                .addIngredients(Ingredient.of(IndustrialMod.STEEL_INGOT.get()));
    }

    @Override
    public void draw(SteelRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "\u2192", 50, 22, 0x404040, false);
        Component time = Component.translatable("jei.industrial.time", FurnaceBlockEntity.COOK_TIME / 20);
        graphics.drawString(font, time, 62, 42, 0x404040, false);
    }
}
