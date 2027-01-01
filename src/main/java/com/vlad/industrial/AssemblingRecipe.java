package com.vlad.industrial;

import java.util.WeakHashMap;
import java.util.Map;
import java.util.Collections;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import java.util.Comparator;
import java.util.List;

/** A blueprint of the assembly machine: data/&lt;namespace&gt;/recipe/*.json of type industrial:assembling. */
public record AssemblingRecipe(List<Cost> costs, ItemStack result, int ticks, int energyPerTick)
        implements Recipe<SingleRecipeInput> {
    public record Cost(Ingredient ingredient, int count) {
        static final Codec<Cost> CODEC = RecordCodecBuilder.create(i -> i.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(Cost::ingredient),
                Codec.intRange(1, 384).fieldOf("count").forGetter(Cost::count)).apply(i, Cost::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Cost> STREAM = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, Cost::ingredient, ByteBufCodecs.VAR_INT, Cost::count, Cost::new);
    }

    /** In the same order on the server and the client, so that an index means the same on both. */
    public static List<RecipeHolder<AssemblingRecipe>> all(Level level) {
        // The collection is replaced on every reload, which drops the old entry.
        return CACHE.computeIfAbsent(level.getRecipeManager().getRecipes(), key ->
                level.getRecipeManager().getAllRecipesFor(IndustrialMod.ASSEMBLING.get()).stream()
                        .sorted(Comparator.comparing((RecipeHolder<AssemblingRecipe> r) -> r.id().toString()))
                        .toList());
    }

    private static final Map<Object, List<RecipeHolder<AssemblingRecipe>>> CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return false;
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return false;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return IndustrialMod.ASSEMBLING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return IndustrialMod.ASSEMBLING.get();
    }

    public static class Serializer implements RecipeSerializer<AssemblingRecipe> {
        private static final MapCodec<AssemblingRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Cost.CODEC.listOf().fieldOf("ingredients").forGetter(AssemblingRecipe::costs),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(AssemblingRecipe::result),
                Codec.intRange(1, 30000).fieldOf("time").forGetter(AssemblingRecipe::ticks),
                Codec.intRange(1, 400).fieldOf("energy_per_tick").forGetter(AssemblingRecipe::energyPerTick))
                .apply(i, AssemblingRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, AssemblingRecipe> STREAM = StreamCodec.composite(
                Cost.STREAM.apply(ByteBufCodecs.list()), AssemblingRecipe::costs,
                ItemStack.STREAM_CODEC, AssemblingRecipe::result,
                ByteBufCodecs.VAR_INT, AssemblingRecipe::ticks,
                ByteBufCodecs.VAR_INT, AssemblingRecipe::energyPerTick,
                AssemblingRecipe::new);

        @Override
        public MapCodec<AssemblingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AssemblingRecipe> streamCodec() {
            return STREAM;
        }
    }
}
