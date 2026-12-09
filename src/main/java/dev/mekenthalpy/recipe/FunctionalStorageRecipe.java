package dev.mekenthalpy.recipe;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.EnthalpyItems;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** A shaped craft whose result has block-specific behavior. The finishing die is reusable. */
public final class FunctionalStorageRecipe extends ShapedRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, Enthalpy.MOD_ID);
    private static final DeferredHolder<RecipeSerializer<?>, Serializer> SERIALIZER = SERIALIZERS.register("functional_storage", Serializer::new);

    private FunctionalStorageRecipe(ShapedRecipe recipe) {
        super(recipe.getGroup(), recipe.category(), recipe.pattern, recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
    }

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        var remaining = super.getRemainingItems(input);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).is(EnthalpyItems.PACKING_3X3_DIE.get())) {
                remaining.set(slot, input.getItem(slot).copyWithCount(1));
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER.get();
    }

    private static final class Serializer implements RecipeSerializer<FunctionalStorageRecipe> {
        private static final MapCodec<FunctionalStorageRecipe> CODEC = RecipeSerializer.SHAPED_RECIPE.codec().xmap(FunctionalStorageRecipe::new, recipe -> recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, FunctionalStorageRecipe> STREAM = RecipeSerializer.SHAPED_RECIPE.streamCodec().map(FunctionalStorageRecipe::new, recipe -> recipe);

        @Override public MapCodec<FunctionalStorageRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, FunctionalStorageRecipe> streamCodec() { return STREAM; }
    }
}
