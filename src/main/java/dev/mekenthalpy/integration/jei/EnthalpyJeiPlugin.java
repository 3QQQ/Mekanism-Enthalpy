package dev.mekenthalpy.integration.jei;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.duct.DuctCover;
import dev.mekenthalpy.duct.DuctCoverRecipe;
import dev.mekenthalpy.duct.Ducts;
import dev.mekenthalpy.miner.VeinCatalogue;
import dev.mekenthalpy.client.AutomationScreen;
import dev.mekenthalpy.client.ColdFormerScreen;
import dev.mekenthalpy.client.CombustionDynamoScreen;
import dev.mekenthalpy.client.DuctPortScreen;
import dev.mekenthalpy.client.StationScreen;
import dev.mekenthalpy.client.SteamDynamoScreen;
import dev.mekenthalpy.client.ThermalMediatorScreen;
import dev.mekenthalpy.client.WorkbenchScreen;
import dev.mekenthalpy.client.FactoryProcessingScreen;
import dev.mekenthalpy.client.FluidTransposerScreen;
import dev.mekenthalpy.client.FractionatorScreen;
import dev.mekenthalpy.client.InductionReclaimerScreen;
import dev.mekenthalpy.client.OrganicInfuserScreen;
import dev.mekenthalpy.client.RockMelterScreen;
import dev.mekenthalpy.client.SolidProcessorScreen;
import dev.mekenthalpy.client.WetSieveScreen;
import dev.mekenthalpy.fluid.PotionFluid;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.recipe_viewer.GuiElementHandler;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGuiProperties;
import mezz.jei.api.helpers.IPlatformFluidHelper;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

@JeiPlugin
public final class EnthalpyJeiPlugin implements IModPlugin {
    private List<RecipePage> minerals = List.of();
    private List<VeinCatalogue.Card> catalogue = List.of();

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "machines");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // Exact registrations take precedence over JEI's generic container handler.
        for (var screen : List.<Class<? extends GuiMekanism<?>>>of(
                ColdFormerScreen.class, FluidTransposerScreen.class, FractionatorScreen.class, InductionReclaimerScreen.class,
                OrganicInfuserScreen.class, RockMelterScreen.class, SolidProcessorScreen.class, WetSieveScreen.class,
                AutomationScreen.class, CombustionDynamoScreen.class, SteamDynamoScreen.class, ThermalMediatorScreen.class, WorkbenchScreen.class,
                DuctPortScreen.class, StationScreen.class)) {
            registration.addGuiScreenHandler(screen, EnthalpyJeiPlugin::machineGuiProperties);
        }
    }

    private static IGuiProperties machineGuiProperties(GuiMekanism<?> screen) {
        if (screen.width < 2 || screen.height < 2) {
            return null;
        }
        int x = screen.getGuiLeft();
        int y = screen.getGuiTop();
        int width = screen.getXSize();
        int height = screen.getYSize();
        int outsideLeft = x;
        int outsideRight = x + width;
        // Navigation and search reserve the screen bounds, including tabs and open windows.
        for (var area : GuiElementHandler.getGuiExtraAreas(screen)) {
            outsideLeft = Math.min(outsideLeft, area.getX());
            outsideRight = Math.max(outsideRight, area.getX() + area.getWidth());
        }
        float scale = screen instanceof FactoryProcessingScreen<?> factory ? factory.panelScale() : 1;
        int left = (int) Math.floor(outsideLeft * scale);
        int top = (int) Math.floor(y * scale);
        return new MachineGuiProperties(screen.getClass(), left, top, (int) Math.ceil(outsideRight * scale) - left,
                (int) Math.ceil((y + height) * scale) - top, screen.width, screen.height);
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
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(VanillaTypes.ITEM_STACK, Ducts.COVER.get(), new ISubtypeInterpreter<ItemStack>() {
            @Override public Object getSubtypeData(ItemStack stack, UidContext context) {
                return DuctCover.materialId(stack);
            }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
                return java.util.Objects.toString(getSubtypeData(stack, context), "");
            }
        });
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        registration.getCraftingCategory().addExtension(DuctCoverRecipe.class, DuctCoverCrafting.INSTANCE);
    }

    @Override
    public void registerAdvanced(IAdvancedRegistration registration) {
        registration.addTypedRecipeManagerPlugin(RecipeTypes.CRAFTING, DuctCoverCrafting.INSTANCE);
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
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) {
            AePatternTransfer.register(registration);
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level != null) {
            for (var catalog : RecipeCatalog.values()) {
                var pages = catalog.recipes(level);
                if (catalog == RecipeCatalog.VIRTUAL_MINING) {
                    minerals = pages;
                    catalogue = VeinCatalogue.client();
                }
                registration.addRecipes(catalog.type, pages);
            }
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        VeinCatalogue.onChange(() -> updateMinerals(manager));
        updateMinerals(manager);
        var recovery = manager.createRecipeLookup(RecipeCatalog.RECLAIMING_SAW.type).get()
                .map(RecipePage::id).collect(Collectors.toUnmodifiableSet());
        if (!recovery.isEmpty()) {
            manager.getRecipeType(ResourceLocation.fromNamespaceAndPath("mekanism", "sawing"))
                    .ifPresent(nativeType -> hideOverlappingRecipes(manager, nativeType, recovery));
        }
    }

    @Override
    public void onRuntimeUnavailable() {
        VeinCatalogue.onChange(null);
        minerals = List.of();
        catalogue = List.of();
    }

    private void updateMinerals(IRecipeManager manager) {
        var next = VeinCatalogue.client();
        if (catalogue == next || Minecraft.getInstance().level == null) return;
        var type = RecipeCatalog.VIRTUAL_MINING;
        if (!minerals.isEmpty()) manager.hideRecipes(type.type, minerals);
        minerals = type.recipes(Minecraft.getInstance().level);
        if (!minerals.isEmpty()) manager.addRecipes(type.type, minerals);
        catalogue = next;
    }

    private static <T> void hideOverlappingRecipes(IRecipeManager manager, RecipeType<T> nativeType, Set<ResourceLocation> displayed) {
        var category = manager.getRecipeCategory(nativeType);
        var overlaps = manager.createRecipeLookup(nativeType).get()
                .filter(recipe -> displayed.contains(category.getRegistryName(recipe))).toList();
        manager.hideRecipes(nativeType, overlaps);
    }

    private record MachineGuiProperties(Class<? extends Screen> screenClass, int guiLeft, int guiTop,
                                        int guiXSize, int guiYSize, int screenWidth, int screenHeight) implements IGuiProperties {
    }
}
