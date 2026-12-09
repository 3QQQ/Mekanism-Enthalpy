package dev.mekenthalpy.mixin;

import dev.mekenthalpy.recipe.AdaptiveSawingRecipes;
import dev.mekenthalpy.recipe.EnrichmentFallbacks;
import dev.mekenthalpy.recipe.ReclaimingSawingRecipe;
import java.util.HashSet;
import java.util.List;
import mekanism.common.recipe.MekanismRecipeType;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MekanismRecipeType.class, remap = false)
abstract class NativeRecipePriorityMixin {
    @Inject(method = "getRecipesUncached", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$resolveNativeRecipes(RecipeManager manager, RegistryAccess context,
                                                    CallbackInfoReturnable<List<? extends RecipeHolder<?>>> result) {
        if ((Object) this == MekanismRecipeType.ENRICHING.get()) {
            result.setReturnValue(EnrichmentFallbacks.preferDedicatedRecipes(result.getReturnValue()));
            return;
        }
        if ((Object) this != MekanismRecipeType.SAWING.get()) {
            return;
        }
        var recipes = result.getReturnValue();
        var replaced = new HashSet<ResourceLocation>();
        for (var holder : recipes) {
            if (holder.value() instanceof ReclaimingSawingRecipe recipe && !recipe.isIncomplete()) {
                recipe.replaces().ifPresent(replaced::add);
            }
        }
        var explicit = replaced.isEmpty() ? recipes : recipes.stream().filter(holder -> !replaced.contains(holder.id())).toList();
        result.setReturnValue(AdaptiveSawingRecipes.supplement(manager, context, explicit));
    }
}
