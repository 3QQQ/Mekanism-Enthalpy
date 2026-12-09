package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.fluid.PotionFluid;
import java.util.Set;
import java.util.stream.Collectors;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.fluids.FluidStack;

@JeiPlugin
public final class EnthalpyJeiPlugin implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "machines");
    }

    @Override
    public <T> void registerFluidSubtypes(ISubtypeRegistration registration, IPlatformFluidHelper<T> helper) {
        registration.registerSubtypeInterpreter(NeoForgeTypes.FLUID_STACK, PotionFluid.SOURCE.get(), new ISubtypeInterpreter<FluidStack>() {
            @Override
            public Object getSubtypeData(FluidStack stack, UidContext context) {
                return PotionFluid.contents(stack);
            }

            @Override
            public String getLegacyStringSubtypeInfo(FluidStack stack, UidContext context) {
                return PotionFluid.contents(stack).toString();
            }
        });
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        for (var catalog : RecipeCatalog.values()) {
            registration.addRecipeCategories(new MachineRecipeCategory(catalog, catalog.machines().getFirst(), gui));
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (var catalog : RecipeCatalog.values()) {
            registration.addRecipeCatalysts(catalog.type, catalog.machines().toArray(ItemLike[]::new));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (var catalog : RecipeCatalog.values()) {
                registration.addRecipes(catalog.type, catalog.recipes(level));
            }
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var recovery = manager.createRecipeLookup(RecipeCatalog.RECLAIMING_SAW.type).get()
                .map(RecipePage::id).collect(Collectors.toUnmodifiableSet());
        if (!recovery.isEmpty()) {
            manager.getRecipeType(ResourceLocation.fromNamespaceAndPath("mekanism", "sawing"))
                    .ifPresent(nativeType -> hideOverlappingRecipes(manager, nativeType, recovery));
        }
    }

    private static <T> void hideOverlappingRecipes(IRecipeManager manager, RecipeType<T> nativeType, Set<ResourceLocation> displayed) {
        var category = manager.getRecipeCategory(nativeType);
        var overlaps = manager.createRecipeLookup(nativeType).get()
                .filter(recipe -> displayed.contains(category.getRegistryName(recipe))).toList();
        manager.hideRecipes(nativeType, overlaps);
    }
}
