package dev.mekenthalpy.machine;

import dev.mekenthalpy.recipe.ElementalRecipe;
import dev.mekenthalpy.recipe.ElementalRecipe.Kind;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/** The same ordered recipes drive port validation and actual payment. */
final class ElementalRecipes {
    private final MachineRecipeIndex<ElementalRecipe.Input, ElementalRecipe> index =
            new MachineRecipeIndex<>(ElementalRecipe.TYPE, ElementalRecipe.CODEC.codec());

    boolean accepts(ServerLevel level, Kind kind, FluidStack fluid) {
        for (var entry : index.entries(level)) {
            var recipe = entry.holder().value();
            if (recipe.kind() == kind && recipe.fluid().ingredient().test(fluid)) return true;
        }
        return false;
    }

    boolean accepts(ServerLevel level, ItemStack item) {
        return index.entries(level).stream().map(entry -> entry.holder().value())
                .anyMatch(r -> r.kind() == Kind.REACTION && r.reactant().orElseThrow().ingredient().test(item));
    }

    @Nullable ElementalRecipe find(ServerLevel level, Kind kind, FluidStack fluid, ItemStack item) {
        if (fluid.isEmpty()) return null;
        for (var entry : index.entries(level)) {
            var recipe = entry.holder().value();
            if (recipe.kind() == kind && recipe.fluid().test(fluid)
                    && (kind != Kind.REACTION || recipe.reactant().orElseThrow().test(item))) return recipe;
        }
        return null;
    }
}
