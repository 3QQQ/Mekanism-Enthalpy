package dev.mekenthalpy.recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.CompoundIngredient;
import net.neoforged.neoforge.common.crafting.DifferenceIngredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import org.jetbrains.annotations.Nullable;

/** Subtract higher-priority inputs without expanding a component-sensitive ingredient into plain items. */
final class ClaimedRecipeInputs {
    private final Set<Item> simple = new HashSet<>();
    private final Set<Ingredient> specific = new LinkedHashSet<>();

    void add(Ingredient input) {
        if (input.isSimple()) Arrays.stream(input.getItems()).map(ItemStack::getItem).forEach(simple::add);
        else specific.add(input);
    }

    @Nullable
    Ingredient remaining(Ingredient input) {
        if (specific.contains(input)) return null;
        var excluded = new ArrayList<>(specific);
        if (input.isSimple() || input.getCustomIngredient() instanceof DataComponentIngredient) {
            var examples = input.getItems();
            var blocked = Arrays.stream(examples).filter(stack -> simple.contains(stack.getItem())).toList();
            if (blocked.size() == examples.length && (input.isSimple() || examples.length > 0)) return null;
            if (!blocked.isEmpty()) excluded.add(Ingredient.of(blocked.stream()));
        } else if (!simple.isEmpty()) {
            // An arbitrary custom ingredient can accept items beyond its display examples.
            excluded.add(Ingredient.of(simple.stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).map(Item::getDefaultInstance)));
        }
        return excluded.isEmpty() ? input : DifferenceIngredient.of(input, CompoundIngredient.of(excluded.toArray(Ingredient[]::new)));
    }
}
