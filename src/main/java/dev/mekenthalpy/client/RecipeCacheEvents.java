package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.recipe.AdaptiveBrewingRecipes;
import dev.mekenthalpy.recipe.AdaptiveMetalworkingRecipes;
import dev.mekenthalpy.recipe.AdaptivePressingRecipes;
import dev.mekenthalpy.recipe.AdaptiveProcessingRecipes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class RecipeCacheEvents {
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void recipesUpdated(RecipesUpdatedEvent event) {
        AdaptiveBrewingRecipes.invalidate(event.getRecipeManager());
        AdaptiveProcessingRecipes.invalidate(event.getRecipeManager());
        AdaptivePressingRecipes.invalidate(event.getRecipeManager());
        AdaptiveMetalworkingRecipes.invalidate(event.getRecipeManager());
    }
}
