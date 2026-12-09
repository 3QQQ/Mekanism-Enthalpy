package dev.mekenthalpy.recipe;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public record PotionCakeRecipe(ShapedRecipe recipe) implements CraftingRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER =
            SERIALIZERS.register("potion_cake", Serializer::new);

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return recipe.matches(input, level)
                && input.items().stream().filter(stack -> stack.is(Items.POTION)).count() == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        var result = recipe.assemble(input, registries);
        input.items().stream().filter(stack -> stack.is(Items.POTION)).findFirst()
                .ifPresent(stack -> result.set(DataComponents.POTION_CONTENTS,
                        stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY)));
        return result;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = CraftingRecipe.super.getRemainingItems(input);
        for (int i = 0; i < input.size(); i++) {
            if (input.getItem(i).is(Items.POTION)) {
                remaining.set(i, new ItemStack(Items.GLASS_BOTTLE));
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return recipe.canCraftInDimensions(width, height);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return recipe.getResultItem(registries);
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return recipe.getIngredients();
    }

    @Override
    public CraftingBookCategory category() {
        return recipe.category();
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<PotionCakeRecipe> {
        private static final MapCodec<PotionCakeRecipe> CODEC =
                RecipeSerializer.SHAPED_RECIPE.codec().xmap(PotionCakeRecipe::new, PotionCakeRecipe::recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, PotionCakeRecipe> STREAM =
                ByteBufCodecs.fromCodecWithRegistries(CODEC.codec());

        @Override
        public MapCodec<PotionCakeRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, PotionCakeRecipe> streamCodec() {
            return STREAM;
        }
    }
}
