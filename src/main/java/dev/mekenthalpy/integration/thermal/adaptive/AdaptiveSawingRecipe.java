package dev.mekenthalpy.integration.thermal.adaptive;

import dev.mekenthalpy.Enthalpy;
import mekanism.api.recipes.SawmillRecipe;
import mekanism.api.recipes.ingredients.ItemStackIngredient;
import mekanism.common.recipe.impl.SawmillIRecipe;
import mekanism.common.recipe.serializer.SawmillRecipeSerializer;
import mekanism.common.registries.MekanismItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** A MEK sawing recipe with one guaranteed sawdust plus one independent bonus roll. */
public final class AdaptiveSawingRecipe extends SawmillIRecipe {
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, Enthalpy.MOD_ID);
    private static final RegistryObject<RecipeSerializer<SawmillRecipe>> SERIALIZER = SERIALIZERS.register("log_sawing",
            () -> new SawmillRecipeSerializer<>(AdaptiveSawingRecipe::new));

    public static void register(IEventBus bus) {
        SERIALIZERS.register(bus);
    }

    AdaptiveSawingRecipe(ResourceLocation id, ItemStackIngredient input, ItemStack main, ItemStack extra, double chance) {
        super(id, input, main, extra, chance);
        if (!extra.is(MekanismItems.SAWDUST.get()) || extra.getCount() != 1 || main.isEmpty() || !Double.isFinite(chance)) {
            throw new IllegalArgumentException("Expected boards and one bonus sawdust in " + id);
        }
    }

    @Override public RecipeSerializer<SawmillRecipe> getSerializer() {
        return SERIALIZER.get();
    }

    @Override public ChanceOutput getOutput(ItemStack input) {
        return new ChanceOutput(RANDOM.nextDouble()) {
            @Override public ItemStack getMaxSecondaryOutput() {
                return dust(getSecondaryChance() > 0);
            }
            @Override public ItemStack getSecondaryOutput() {
                return dust(rand < getSecondaryChance());
            }
            @Override public ItemStack nextSecondaryOutput() {
                return dust(RANDOM.nextDouble() < getSecondaryChance());
            }
            private ItemStack dust(boolean bonus) {
                return new ItemStack(MekanismItems.SAWDUST.get(), bonus ? 2 : 1);
            }
        };
    }
}
