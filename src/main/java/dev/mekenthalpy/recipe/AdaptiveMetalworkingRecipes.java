package dev.mekenthalpy.recipe;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.forgebound.ForgeboundMeltingBridge;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

/** Uses the loaded Productive Metalworks recipes as fallbacks for the two MKE machines. */
public final class AdaptiveMetalworkingRecipes {
    private static final String PROVIDER = "productivemetalworks";
    private static final String CASTING = "adaptive/metalworks/casting/";
    private static final String MELTING = "adaptive/metalworks/melting/";
    private static final int STANDARD_FOUNDRY_TEMPERATURE = 1_000;
    private static final Map<RecipeManager, List<RecipeHolder<RockMeltingRecipe>>> MELTING_CACHE = new WeakHashMap<>();
    private static final Map<RecipeManager, List<RecipeHolder<ColdFormingRecipe>>> CASTING_CACHE = new WeakHashMap<>();
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Map<RockMeltingRecipe, SizedIngredient> MELTING_SOURCES = new MapMaker().weakKeys().makeMap();
    private static final Map<ColdFormingRecipe, Ingredient> CASTING_SOURCES = new MapMaker().weakKeys().makeMap();

    // Exclusions are checked against the current batch, independent of the source's saved processing definition.
    public static final Codec<RockMeltingRecipe> MELTING_SIGNATURE = RockMeltingRecipe.CODEC.codec().xmap(Function.identity(), recipe -> {
        var source = MELTING_SOURCES.get(recipe);
        return source == null ? recipe : new RockMeltingRecipe(source, recipe.output(), recipe.ticks(),
                recipe.energyPerTick(), recipe.minimumEnergy(), recipe.heatRetentionTicks());
    });
    public static final Codec<ColdFormingRecipe> CASTING_SIGNATURE = ColdFormingRecipe.CODEC.codec().xmap(Function.identity(), recipe -> {
        var source = CASTING_SOURCES.get(recipe);
        return source == null ? recipe : new ColdFormingRecipe(recipe.liquid(), Optional.of(source), recipe.output(), recipe.ticks(),
                recipe.energyPerTick(), recipe.consumeMold());
    });

    private AdaptiveMetalworkingRecipes() {}

    public static synchronized List<RecipeHolder<RockMeltingRecipe>> melting(RecipeManager manager) {
        return MELTING_CACHE.computeIfAbsent(manager, AdaptiveMetalworkingRecipes::buildMelting);
    }

    public static synchronized List<RecipeHolder<ColdFormingRecipe>> casting(RecipeManager manager) {
        return CASTING_CACHE.computeIfAbsent(manager, AdaptiveMetalworkingRecipes::buildCasting);
    }

    public static synchronized void invalidate(RecipeManager manager) {
        CASTING_CACHE.remove(manager);
        MELTING_CACHE.remove(manager);
    }

    public static boolean isCasting(ResourceLocation id) {
        return id.getNamespace().equals(Enthalpy.MOD_ID) && id.getPath().startsWith(CASTING);
    }

    public static boolean isMetalworksMelting(ResourceLocation id) {
        return id.getNamespace().equals(Enthalpy.MOD_ID) && id.getPath().startsWith(MELTING);
    }

    public static boolean canChooseMeltingSource(RecipeManager manager) {
        return ModList.get().isLoaded("forgebound") && ModList.get().isLoaded(PROVIDER) && Access.BINDING != null
                && AdaptiveProcessingRule.active(manager, "metalworks_melting") != null;
    }

    private static List<RecipeHolder<RockMeltingRecipe>> buildMelting(RecipeManager manager) {
        var explicit = ForgeboundMeltingBridge.orderedRecipes(manager);
        var rule = AdaptiveProcessingRule.active(manager, "metalworks_melting");
        if (rule == null || !ModList.get().isLoaded(PROVIDER) || Access.BINDING == null) return explicit;
        var access = Access.BINDING;
        var claimed = new ClaimedRecipeInputs();
        explicit.stream().filter(holder -> !ForgeboundMeltingBridge.isGenerated(holder.id()))
                .forEach(holder -> claimed.add(holder.value().input().ingredient()));

        var result = new ArrayList<>(explicit);
        try {
            for (var holder : recipes(manager, "item_melting").sorted(Comparator.comparing(RecipeHolder::id)).toList()) {
                var source = holder.value();
                if (source.getClass() != access.meltingType || access.minTemperature.getInt(source) > STANDARD_FOUNDRY_TEMPERATURE
                        || access.maxTemperature.getInt(source) != 0) continue;
                var nativeOutput = (List<?>) access.melted.get(source);
                if (nativeOutput.size() != 1 || !(nativeOutput.getFirst() instanceof FluidStack output)
                        || output.isEmpty() || output.getAmount() > RockMeltingRecipe.TANK_CAPACITY) continue;
                var input = (Ingredient) access.meltingInput.get(source);
                var remaining = claimed.remaining(input);
                var id = id(MELTING, holder.id());
                if (remaining == null || manager.byKey(id).isPresent()) continue;
                var recipe = new RockMeltingRecipe(new SizedIngredient(remaining, 1), output.copy(),
                        rule.ticks(), rule.energyPerTick(), (long) rule.ticks() * rule.energyPerTick(), 0);
                if (remaining != input) MELTING_SOURCES.put(recipe, new SizedIngredient(input, 1));
                result.add(new RecipeHolder<>(id, recipe));
                claimed.add(input);
            }
        } catch (IllegalAccessException | ClassCastException failure) {
            LOGGER.warn("Could not read Productive Metalworks melting recipes", failure);
            return explicit;
        }
        return List.copyOf(result);
    }

    private static List<RecipeHolder<ColdFormingRecipe>> buildCasting(RecipeManager manager) {
        var explicit = manager.getAllRecipesFor(ColdFormingRecipe.TYPE.get()).stream()
                .sorted(Comparator.comparing(RecipeHolder::id)).toList();
        var rule = AdaptiveProcessingRule.active(manager, "metalworks_casting");
        if (rule == null || !ModList.get().isLoaded(PROVIDER) || Access.BINDING == null) return explicit;

        var access = Access.BINDING;
        var result = new ArrayList<>(explicit);
        var sources = Stream.concat(recipes(manager, "item_casting"), recipes(manager, "block_casting"))
                .sorted(Comparator.comparing(RecipeHolder::id)).toList();
        try {
            for (var holder : sources) {
                var source = holder.value();
                if (source.getClass() != access.itemCastingType && source.getClass() != access.blockCastingType) continue;
                var liquid = (SizedFluidIngredient) access.castingLiquid.get(source);
                var cast = (Ingredient) access.cast.get(source);
                var output = (ItemStack) access.castOutput.get(source);
                boolean consume = access.consumeCast.getBoolean(source);
                var mold = cast.equals(Ingredient.EMPTY) ? Optional.<Ingredient>empty() : Optional.of(cast);
                if (liquid.amount() > ColdFormingRecipe.TANK_CAPACITY || output.isEmpty() || output.getCount() > output.getMaxStackSize()
                        || consume && mold.isEmpty() || mold.filter(ingredient -> ingredient.getItems().length == 0).isPresent()) continue;

                var id = id(CASTING, holder.id());
                if (liquid.ingredient().isSimple()) {
                    // Resolve tag members separately so an explicit recipe for one liquid leaves the other members usable.
                    var fluids = Arrays.stream(liquid.ingredient().getStacks()).map(FluidStack::getFluid).distinct()
                            .sorted(Comparator.comparing(BuiltInRegistries.FLUID::getKey)).toList();
                    for (var fluid : fluids) {
                        var key = BuiltInRegistries.FLUID.getKey(fluid);
                        addCast(manager, result, id.withSuffix("/fluid/" + key.getNamespace() + "/" + key.getPath()),
                                SizedFluidIngredient.of(fluid, liquid.amount()), mold, output, consume, rule);
                    }
                } else {
                    addCast(manager, result, id, liquid, mold, output, consume, rule);
                }
            }
        } catch (IllegalAccessException | ClassCastException failure) {
            LOGGER.warn("Could not read Productive Metalworks casting recipes", failure);
            return explicit;
        }
        return List.copyOf(result);
    }

    private static void addCast(RecipeManager manager, List<RecipeHolder<ColdFormingRecipe>> result, ResourceLocation id,
                                SizedFluidIngredient liquid, Optional<Ingredient> mold, ItemStack output, boolean consume,
                                AdaptiveProcessingRule rule) {
        if (manager.byKey(id).isPresent() || liquid.ingredient().getStacks().length == 0
                || result.stream().anyMatch(holder -> holder.id().equals(id))) return;
        var remaining = unclaimedMold(result, liquid, mold);
        if (remaining == null) return;
        var recipe = new ColdFormingRecipe(liquid, remaining, output.copy(), rule.ticks(), rule.energyPerTick(), consume);
        if (!remaining.equals(mold)) CASTING_SOURCES.put(recipe, mold.orElseThrow());
        result.add(new RecipeHolder<>(id, recipe));
    }

    /** Null means every eligible mold is claimed. An empty optional represents casting without a mold. */
    @Nullable
    private static Optional<Ingredient> unclaimedMold(List<RecipeHolder<ColdFormingRecipe>> recipes, SizedFluidIngredient liquid,
                                                       Optional<Ingredient> mold) {
        var claimed = new ClaimedRecipeInputs();
        for (var holder : recipes) {
            var existing = holder.value();
            var given = liquid.ingredient();
            var used = existing.liquid().ingredient();
            boolean sameFeed = used.equals(given) || given.isSimple() && used.isSimple() && Arrays.stream(given.getStacks()).allMatch(used);
            if (!sameFeed) continue;
            if (mold.isEmpty() && existing.mold().isEmpty()) return null;
            existing.mold().ifPresent(claimed::add);
        }
        if (mold.isEmpty()) return mold;
        var remaining = claimed.remaining(mold.orElseThrow());
        return remaining == null ? null : Optional.of(remaining);
    }

    private static Stream<? extends RecipeHolder<?>> recipes(RecipeManager manager, String name) {
        var type = BuiltInRegistries.RECIPE_TYPE.getOptional(ResourceLocation.fromNamespaceAndPath(PROVIDER, name));
        return type.map(value -> manager.getRecipes().stream().filter(holder -> holder.value().getType() == value))
                .orElseGet(Stream::empty);
    }

    private static ResourceLocation id(String prefix, ResourceLocation source) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, prefix + source.getNamespace() + "/" + source.getPath());
    }

    /** Binds only the public recipe data of the optional provider. */
    private static final class Access {
        private static final String PACKAGE = "cy.jdkdigital.productivemetalworks.recipe.";
        private static final Access BINDING = bind();

        private final Class<?> meltingType = Class.forName(PACKAGE + "ItemMeltingRecipe");
        private final Class<?> itemCastingType = Class.forName(PACKAGE + "ItemCastingRecipe");
        private final Class<?> blockCastingType = Class.forName(PACKAGE + "BlockCastingRecipe");
        private final Field meltingInput = meltingType.getField("item");
        private final Field melted = meltingType.getField("result");
        private final Field minTemperature = meltingType.getField("minTemperature");
        private final Field maxTemperature = meltingType.getField("maxTemperature");
        private final Field cast = itemCastingType.getField("cast");
        private final Field castingLiquid = itemCastingType.getField("fluid");
        private final Field castOutput = itemCastingType.getField("result");
        private final Field consumeCast = itemCastingType.getField("consumeCast");

        private Access() throws ReflectiveOperationException {}

        @Nullable
        private static Access bind() {
            try {
                return new Access();
            } catch (ReflectiveOperationException | LinkageError failure) {
                LOGGER.warn("This Productive Metalworks build does not expose the compatible recipe fields", failure);
                return null;
            }
        }
    }
}
