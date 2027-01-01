package com.vlad.industrial.jei;

import com.vlad.industrial.AssemblingRecipe;
import com.vlad.industrial.IndustrialMod;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.Arrays;

public class AssemblingCategory implements IRecipeCategory<AssemblingRecipe> {
    public static final RecipeType<AssemblingRecipe> TYPE =
            RecipeType.create(IndustrialMod.MODID, "assembling", AssemblingRecipe.class);

    private final IDrawable icon;

    public AssemblingCategory(IGuiHelper helper) {
        icon = helper.createDrawableItemStack(new ItemStack(IndustrialMod.ASSEMBLER_ITEM.get()));
    }

    @Override
    public RecipeType<AssemblingRecipe> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("block.industrial.assembler");
    }

    @Override
    public int getWidth() {
        return 130;
    }

    @Override
    public int getHeight() {
        return 54;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, AssemblingRecipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.costs().size(); i++) {
            var cost = recipe.costs().get(i);
            builder.addSlot(RecipeIngredientRole.INPUT, 2 + i % 3 * 18, 2 + i / 3 * 18).addItemStacks(
                    Arrays.stream(cost.ingredient().getItems()).map(s -> s.copyWithCount(cost.count())).toList());
        }
        builder.addSlot(RecipeIngredientRole.OUTPUT, 102, 12).addItemStack(recipe.result());
    }

    @Override
    public void draw(AssemblingRecipe recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX,
                     double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "\u2192", 70, 16, 0x404040, false);
        graphics.drawString(font, recipe.ticks() / 20 + "s, " + recipe.ticks() * recipe.energyPerTick() + " FE",
                2, 42, 0x404040, false);
    }
}
