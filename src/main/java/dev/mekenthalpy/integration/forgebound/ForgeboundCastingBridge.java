package dev.mekenthalpy.integration.forgebound;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.recipe.ColdFormingRecipe;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.DataComponentFluidIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.slf4j.Logger;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class ForgeboundCastingBridge {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PREFIX = "integration/forgebound/cold_forming/generated/";
    private static final int ENERGY_PER_TICK = 25;

    private ForgeboundCastingBridge() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void addReloadListener(AddReloadListenerEvent event) {
        if (!ModList.get().isLoaded("forgebound") || Binding.BRIDGE == null && !ForgeboundMeltingBridge.available()) {
            return;
        }
        var recipes = event.getServerResources().getRecipeManager();
        event.addListener(new SimplePreparableReloadListener<ResourceManager>() {
            @Override
            protected ResourceManager prepare(ResourceManager resources, ProfilerFiller profiler) {
                return resources;
            }

            @Override
            protected void apply(ResourceManager resources, ResourceManager manager, ProfilerFiller profiler) {
                if (Binding.BRIDGE != null) {
                    importRecipes(resources, recipes, Binding.BRIDGE);
                }
                ForgeboundMeltingBridge.importRecipes(resources, recipes);
            }
        });
    }

    private static void importRecipes(ResourceManager resources, RecipeManager manager, Provider provider) {
        try (var defaults = provider.defaultCasts(resources)) {
            var authored = manager.getRecipes().stream().filter(holder -> provider.castingType().isInstance(holder.value()))
                    .sorted(Comparator.comparing(RecipeHolder::id));
            var all = new ArrayList<>(manager.getRecipes());
            var ids = new HashSet<ResourceLocation>();
            all.forEach(holder -> ids.add(holder.id()));
            var coldForming = new ArrayList<>(manager.getAllRecipesFor(ColdFormingRecipe.TYPE.get()));
            int count = 0;
            for (var holder : Stream.concat(authored, defaults.sorted(Comparator.comparing(RecipeHolder::id))).toList()) {
                var source = provider.read(holder.value());
                if (source.fluid().isEmpty() || source.fluid().getAmount() > ColdFormingRecipe.TANK_CAPACITY || source.output().isEmpty()
                        || source.consumeMold() && source.mold().isEmpty() || covered(coldForming, source)) {
                    continue;
                }
                var id = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, PREFIX + holder.id().getNamespace() + "/" + holder.id().getPath());
                if (ids.add(id)) {
                    var liquid = new SizedFluidIngredient(DataComponentFluidIngredient.of(true, source.fluid()), source.fluid().getAmount());
                    var recipe = new ColdFormingRecipe(liquid, source.mold(), source.output().copy(), source.ticks(), ENERGY_PER_TICK,
                            source.consumeMold());
                    var generated = new RecipeHolder<>(id, recipe);
                    all.add(generated);
                    coldForming.add(generated);
                    count++;
                }
            }
            if (count > 0) {
                manager.replaceRecipes(all);
            }
            LOGGER.info("Imported {} Forgebound casting recipes into cold forming", count);
        } catch (ReflectiveOperationException exception) {
            LOGGER.error("Could not load the current Forgebound casting catalog", exception);
        }
    }

    private static boolean covered(List<RecipeHolder<ColdFormingRecipe>> recipes, Source source) {
        return recipes.stream().map(RecipeHolder::value).anyMatch(recipe ->
                recipe.liquid().ingredient().test(source.fluid()) && recipe.mold().equals(source.mold()));
    }

    public static ItemStack output(ServerLevel level, RecipeHolder<ColdFormingRecipe> holder, ItemStack mold, FluidStack liquid) {
        if (!holder.id().getNamespace().equals(Enthalpy.MOD_ID) || !holder.id().getPath().startsWith(PREFIX)) {
            return holder.value().output();
        }
        var provider = Binding.BRIDGE;
        if (provider == null) {
            return ItemStack.EMPTY;
        }
        try {
            var result = (ItemStack) provider.castingResult().invoke(null, level, mold, holder.value().output());
            if (!result.isEmpty()) {
                provider.recordCastCharge().invoke(null, level, result, liquid.copyWithAmount(holder.value().liquid().amount()));
            }
            return result;
        } catch (ReflectiveOperationException exception) {
            LOGGER.error("Could not prepare Forgebound casting output for {}", holder.id(), exception);
            return ItemStack.EMPTY;
        }
    }

    private record Source(Optional<Ingredient> mold, FluidStack fluid, ItemStack output, int ticks, boolean consumeMold) {
    }

    private record Provider(Class<?> castingType, Method mold, Method fluid, Method result, Method coolingTicks, Method consumeMold,
                            Method defaults, Method castingResult, Method recordCastCharge) {
        @SuppressWarnings("unchecked")
        Stream<RecipeHolder<?>> defaultCasts(ResourceManager resources) throws ReflectiveOperationException {
            return (Stream<RecipeHolder<?>>) defaults.invoke(null, resources);
        }

        @SuppressWarnings("unchecked")
        Source read(Object recipe) throws ReflectiveOperationException {
            return new Source((Optional<Ingredient>) mold.invoke(recipe), (FluidStack) fluid.invoke(recipe),
                    (ItemStack) result.invoke(recipe), (int) coolingTicks.invoke(recipe), (boolean) consumeMold.invoke(recipe));
        }
    }

    private static final class Binding {
        private static final Provider BRIDGE = bind();

        private static Provider bind() {
            try {
                var casting = Class.forName("dev.forgebound.metallurgy.CastingRecipe");
                var materials = Class.forName("dev.forgebound.material.MaterialReload");
                var equipment = Class.forName("dev.forgebound.equipment.EquipmentContent");
                return new Provider(casting, casting.getMethod("mold"), casting.getMethod("fluid"), casting.getMethod("result"),
                        casting.getMethod("coolingTicks"), casting.getMethod("consumeMold"),
                        materials.getMethod("equipmentCasts", ResourceManager.class),
                        equipment.getMethod("castingResult", Level.class, ItemStack.class, ItemStack.class),
                        equipment.getMethod("recordCastCharge", ServerLevel.class, ItemStack.class, FluidStack.class));
            } catch (ReflectiveOperationException | LinkageError exception) {
                LOGGER.warn("This Forgebound build does not expose the compatible casting operations", exception);
                return null;
            }
        }
    }
}
