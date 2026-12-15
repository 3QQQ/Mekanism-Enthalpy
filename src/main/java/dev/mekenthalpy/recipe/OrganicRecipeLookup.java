package dev.mekenthalpy.recipe;

import dev.mekenthalpy.recipe.MachineRecipeIndex.Entry;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

/** One immutable catalogue per server reload, with lazy, ordered candidate lists shared by every lane. */
public final class OrganicRecipeLookup {
    private static final Map<RecipeManager, OrganicRecipeLookup> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private final List<Entry<OrganicInfusingRecipe>> recipes;
    private final Map<Item, List<Entry<OrganicInfusingRecipe>>> byItem = new ConcurrentHashMap<>();

    private OrganicRecipeLookup(ServerLevel level) {
        // Do not retain a MachineRecipeIndex or level here. Either would pin the weak key across /reload.
        recipes = new MachineRecipeIndex<>(OrganicInfusingRecipe.TYPE, OrganicInfusingRecipe.PROCESSING_SIGNATURE).entries(level);
    }

    public static OrganicRecipeLookup get(ServerLevel level) {
        return CACHE.computeIfAbsent(level.getRecipeManager(), ignored -> new OrganicRecipeLookup(level));
    }

    public List<Entry<OrganicInfusingRecipe>> all() {
        return recipes;
    }

    public List<Entry<OrganicInfusingRecipe>> candidates(ItemStack seed) {
        if (seed.isEmpty()) return List.of();
        return byItem.computeIfAbsent(seed.getItem(), item -> {
            var base = item.getDefaultInstance();
            return recipes.stream().filter(entry -> {
                var ingredient = entry.holder().value().seed().ingredient();
                // Custom ingredients may depend on components. The actual match still uses the live stack.
                return ingredient.isCustom() || ingredient.test(base);
            }).toList();
        });
    }
}
