package dev.mekenthalpy.recipe;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import mekanism.api.recipes.basic.BasicEnrichingRecipe;
import mekanism.api.recipes.ingredients.ItemStackIngredient;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

/** Leaves the two Foundation ore recipes available for inputs without a dedicated enrichment rule. */
public final class EnrichmentFallbacks {
    private static final Set<ResourceLocation> FOUNDATIONS = Set.of(
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "foundation/cinnabar/ore_to_mineral"),
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "foundation/sulfur/ore_to_mineral"));

    private EnrichmentFallbacks() {}

    public static List<? extends RecipeHolder<?>> preferDedicatedRecipes(List<? extends RecipeHolder<?>> recipes) {
        if (recipes.stream().noneMatch(holder -> FOUNDATIONS.contains(holder.id()))) return recipes;

        var dedicatedInputs = recipes.stream().filter(holder -> !FOUNDATIONS.contains(holder.id()))
                .map(RecipeHolder::value).filter(recipe -> recipe.getClass() == BasicEnrichingRecipe.class)
                .map(BasicEnrichingRecipe.class::cast)
                .filter(recipe -> !recipe.getOutputRaw().isEmpty() && recipe.getInput().ingredient().count() == 1)
                .map(recipe -> recipe.getInput().ingredient().ingredient()).toList();
        var resolved = new ArrayList<RecipeHolder<?>>(recipes.size());
        for (var holder : recipes) {
            if (!FOUNDATIONS.contains(holder.id()) || holder.value().getClass() != BasicEnrichingRecipe.class) {
                resolved.add(holder);
                continue;
            }
            var fallback = (BasicEnrichingRecipe) holder.value();
            var sizedInput = fallback.getInput().ingredient();
            if (sizedInput.count() != 1) {
                resolved.add(holder);
                continue;
            }
            var input = sizedInput.ingredient();
            // Use the current ingredient predicates, including pack-supplied tag exclusions and components.
            var claimed = new ClaimedRecipeInputs();
            for (var ingredient : dedicatedInputs) {
                if (intersects(input, ingredient)) claimed.add(ingredient);
            }
            var remaining = claimed.remaining(input);
            if (remaining == input) {
                resolved.add(holder);
            } else if (remaining != null && !remaining.hasNoItems()) {
                var eligible = ItemStackIngredient.of(new SizedIngredient(remaining, sizedInput.count()));
                resolved.add(new RecipeHolder<>(holder.id(), new BasicEnrichingRecipe(eligible, fallback.getOutputRaw().copy())));
            }
        }
        return resolved;
    }

    private static boolean intersects(Ingredient left, Ingredient right) {
        if (left.equals(right)) return true;
        return Stream.concat(Arrays.stream(left.getItems()), Arrays.stream(right.getItems()))
                .anyMatch(stack -> left.test(stack) && right.test(stack));
    }
}
