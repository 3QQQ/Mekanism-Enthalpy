package dev.mekenthalpy.integration.thermal.adaptive;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraftforge.common.crafting.DifferenceIngredient;

/** Almost Unified may broaden a stock Thermal input into the same tag as a source-specific compatibility recipe. */
final class MaterialCompatibility {
    private record Input(RecipeType<?> type, Item item) {}
    private record Owner(String namespace, ItemStack output) {}

    private MaterialCompatibility() {}

    static int narrowOverlaps(List<Recipe<?>> entries, RegistryAccess access, ProcessingRules rules, MaterialResolver materials) {
        if (!rules.enabled() || !materials.hasUnifier()) {
            return 0;
        }
        var existing = new HashMap<Input, Owner>();
        for (var recipe : entries) {
            String mod = recipe.getId().getNamespace();
            if (!(mod.equals("mekanism") || mod.equals("occultism") || mod.equals("thermal") || mod.equals("evolvedmekanism")) || !ordinary(recipe)
                    || !rules.allows(recipe.getId())) {
                continue;
            }
            var source = recipe.getIngredients().get(0);
            boolean compatibility = source instanceof DifferenceIngredient
                    && source.toJson().toString().contains("mekenthalpy:thermal_recipe_inputs/");
            for (var stack : source.getItems()) {
                if (!materials.allowed(stack) || stack.hasTag()) {
                    continue;
                }
                var key = new Input(recipe.getType(), stack.getItem());
                String owner = MaterialResolver.id(stack.getItem()).getNamespace();
                if (owner.equals(mod)) {
                    existing.put(key, new Owner(mod, recipe.getResultItem(access)));
                } else if (compatibility && !owner.equals("thermal")) {
                    existing.putIfAbsent(key, new Owner(mod, recipe.getResultItem(access)));
                }
            }
        }
        int changed = 0;
        for (var iterator = entries.listIterator(); iterator.hasNext();) {
            var recipe = iterator.next();
            var id = recipe.getId();
            boolean thermal = id.getNamespace().equals("thermal")
                    && (id.getPath().startsWith("storage/") || id.getPath().startsWith("smelting/"));
            boolean occultism = id.getNamespace().equals("occultism")
                    && id.getPath().matches("(smelting|blasting)/(copper|gold|iron|silver)_ingot_from_(dust|raw)");
            boolean evolved = id.getNamespace().equals("evolvedmekanism")
                    && id.getPath().matches("processing/(tin|lead)/ingot/from_ore_(smelting|blasting)");
            boolean compatibility = id.getNamespace().equals("mekanism") && ordinary(recipe)
                    && recipe.getIngredients().get(0) instanceof DifferenceIngredient difference
                    && difference.toJson().toString().contains("mekenthalpy:thermal_recipe_inputs/");
            if (!(thermal || occultism || evolved || compatibility) || !rules.allows(id) || !ordinary(recipe)) {
                continue;
            }
            Ingredient input = recipe.getIngredients().get(0);
            ItemStack output = recipe.getResultItem(access);
            if (!compatibility && input.getClass() != Ingredient.class || output.hasTag()) {
                continue;
            }
            var options = input.getItems();
            var retained = java.util.Arrays.stream(options).filter(stack -> !sameOutput(existing, recipe, stack, output))
                    .map(ItemStack::copy).toList();
            if (retained.size() < options.length) {
                if (retained.isEmpty()) {
                    iterator.remove();
                } else {
                    iterator.set(copy(recipe, Ingredient.of(retained.stream()), output.copy()));
                }
                changed++;
            }
        }
        return changed;
    }

    private static boolean ordinary(Recipe<?> recipe) {
        var type = recipe.getClass();
        return (type == BlastingRecipe.class || type == SmeltingRecipe.class || type == ShapelessRecipe.class || type == ShapedRecipe.class)
                && recipe.getIngredients().size() == 1 && !recipe.isSpecial();
    }

    private static boolean sameOutput(Map<Input, Owner> existing, Recipe<?> recipe, ItemStack stack, ItemStack output) {
        var other = existing.get(new Input(recipe.getType(), stack.getItem()));
        return other != null && !other.namespace().equals(recipe.getId().getNamespace())
                && !stack.hasTag() && stack.getCount() == 1 && ItemStack.matches(output, other.output());
    }

    private static Recipe<?> copy(Recipe<?> source, Ingredient input, ItemStack output) {
        var id = source.getId();
        String group = source.getGroup();
        if (source instanceof SmeltingRecipe recipe) {
            return new SmeltingRecipe(id, group, recipe.category(), input, output, recipe.getExperience(), recipe.getCookingTime());
        }
        if (source instanceof BlastingRecipe recipe) {
            return new BlastingRecipe(id, group, recipe.category(), input, output, recipe.getExperience(), recipe.getCookingTime());
        }
        var ingredients = NonNullList.of(Ingredient.EMPTY, input);
        if (source instanceof ShapelessRecipe recipe) {
            return new ShapelessRecipe(id, group, recipe.category(), output, ingredients);
        }
        var shaped = (ShapedRecipe) source;
        return new ShapedRecipe(id, group, shaped.category(), 1, 1, ingredients, output, shaped.showNotification());
    }
}
