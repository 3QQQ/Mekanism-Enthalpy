package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.client.ThermalFactoryScreen;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.helpers.IJeiHelpers;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class EnthalpyJeiPlugin implements IModPlugin {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "thermal_factories");

    @Override
    public ResourceLocation getPluginUid() {
        return ID;
    }

    @Override
    public void registerCategories(mezz.jei.api.registration.IRecipeCategoryRegistration registration) {
        if (ThermalEndpoints.available()) {
            registration.addRecipeCategories(new WetSievingCategory(registration.getJeiHelpers().getGuiHelper()));
        }
    }

    @Override
    public void registerRecipes(mezz.jei.api.registration.IRecipeRegistration registration) {
        if (ThermalEndpoints.available()) {
            registration.addRecipes(WetSievingCategory.TYPE, dev.mekenthalpy.integration.thermal.WetSievingRecipe.recipes());
        }
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        if (!ThermalEndpoints.available()) {
            return;
        }
        var recipeTypes = thermalRecipeTypes(registration.getJeiHelpers());
        for (Variant variant : Variant.values()) {
            String machine = variant.process().machine();
            var factory = new ItemStack(variant.block());
            var recipeType = recipeTypes.get(machine);
            if (recipeType != null) {
                registration.addRecipeCatalyst(factory, recipeType);
            }
            if (variant.supportsCatalyst()) {
                var catalystType = recipeTypes.get(machine + "_catalyst");
                if (catalystType != null) {
                    registration.addRecipeCatalyst(factory, catalystType);
                }
            }
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        if (!ThermalEndpoints.available()) {
            return;
        }
        var recipeTypes = thermalRecipeTypes(registration.getJeiHelpers());
        registration.addGuiContainerHandler(ThermalFactoryScreen.class, new IGuiContainerHandler<ThermalFactoryScreen>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(ThermalFactoryScreen screen, double mouseX, double mouseY) {
                var recipeType = recipeTypes.get(screen.getMenu().variant().process().machine());
                if (recipeType == null) {
                    return List.of();
                }
                return screen.progressAreaAt(mouseX, mouseY)
                        .map(area -> List.of(IGuiClickableArea.createBasic(area.getX(), area.getY(),
                                area.getWidth(), area.getHeight(), recipeType)))
                        .orElseGet(List::of);
            }
        });
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        if (!ThermalEndpoints.available()) {
            return;
        }
        var recipeTypes = thermalRecipeTypes(registration.getJeiHelpers());
        for (Process process : Process.values()) {
            if (process == Process.REFINING) {
                continue;
            }
            var recipeType = recipeTypes.get(process.machine());
            if (recipeType != null) {
                registerFactoryTransfer(registration, recipeType);
            }
        }
    }

    private static <R> void registerFactoryTransfer(IRecipeTransferRegistration registration, RecipeType<R> recipeType) {
        registration.addRecipeTransferHandler(new FactoryRecipeTransferHandler<>(recipeType, registration.getTransferHelper()), recipeType);
    }

    private static Map<String, RecipeType<?>> thermalRecipeTypes(IJeiHelpers helpers) {
        Map<String, RecipeType<?>> types = helpers.getAllRecipeTypes()
                .filter(type -> type.getUid().getNamespace().equals("thermal"))
                .collect(Collectors.toMap(type -> type.getUid().getPath(), Function.identity()));
        types.put(Process.WET_SIEVING.machine(), WetSievingCategory.TYPE);
        return types;
    }
}
