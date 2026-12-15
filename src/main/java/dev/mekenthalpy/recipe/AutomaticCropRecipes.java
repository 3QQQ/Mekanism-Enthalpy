package dev.mekenthalpy.recipe;

import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.mysticalagriculture.MysticalCropAccess;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.SpecialPlantable;
import net.neoforged.neoforge.common.conditions.ICondition;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

/** Derive ordinary synchronized recipes once per reload, before clients receive the recipe book. */
@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class AutomaticCropRecipes {
    private static final ResourceLocation OPTIONS = key("mekenthalpy/automatic_crops.json");

    private record Options(boolean enabled, int water, int ticks, int energy, boolean retain) {
        static final Codec<Options> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Options::enabled),
                Codec.intRange(1, OrganicInfusingRecipe.TANK_CAPACITY).optionalFieldOf("water", 250).forGetter(Options::water),
                Codec.intRange(1, 72_000).optionalFieldOf("ticks", 500).forGetter(Options::ticks),
                Codec.intRange(1, 1_000_000_000).optionalFieldOf("energy_per_tick", 100).forGetter(Options::energy),
                Codec.BOOL.optionalFieldOf("retain_seed", true).forGetter(Options::retain)
        ).apply(instance, Options::new));
    }

    private record Rules(Options options, List<CropFamilyRules.Rule> families) {}

    private AutomaticCropRecipes() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void register(AddReloadListenerEvent event) {
        var manager = event.getServerResources().getRecipeManager();
        var access = event.getRegistryAccess();
        var context = event.getConditionContext();
        event.addListener(new SimplePreparableReloadListener<Rules>() {
            @Override
            protected Rules prepare(ResourceManager resources, ProfilerFiller profiler) {
                try (var reader = resources.openAsReader(OPTIONS)) {
                    var options = Options.CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow();
                    return new Rules(options, options.enabled() ? CropFamilyRules.read(resources) : List.of());
                } catch (IOException | RuntimeException ex) {
                    throw new IllegalArgumentException("Invalid organic crop rules in " + OPTIONS, ex);
                }
            }

            @Override
            protected void apply(Rules rules, ResourceManager resources, ProfilerFiller profiler) {
                if (rules.options().enabled()) append(manager, access, context, rules.options(), CropFamilyRules.resolve(rules.families(), access));
            }
        });
    }

    private static void append(RecipeManager manager, RegistryAccess access, ICondition.IContext context, Options options, CropFamilyRules families) {
        // Tags in the live registry still belong to the previous reload here. Read the pending tag set.
        var tags = context.getAllTags(Registries.ITEM);
        Set<Item> claimed = new HashSet<>();
        tags.getOrDefault(key("automatic_crop_exclusions"), List.of()).forEach(item -> claimed.add(item.value()));
        for (var holder : manager.getAllRecipesFor(OrganicInfusingRecipe.TYPE.get())) {
            // A historical recipe may finish already paid work, but cannot start a new batch.
            if (holder.value().resumeOnly()) continue;
            var seed = holder.value().seed().ingredient();
            if (seed.isCustom()) {
                for (var item : seed.getItems()) claimed.add(item.getItem());
            } else {
                for (var value : seed.getValues()) {
                    if (value instanceof Ingredient.ItemValue single) claimed.add(single.item().getItem());
                    if (value instanceof Ingredient.TagValue group) {
                        context.getTag(group.tag()).forEach(item -> claimed.add(item.value()));
                    }
                }
            }
        }
        Map<Item, Set<Item>> paired = new HashMap<>();
        tags.forEach((id, items) -> {
            if (id.getNamespace().equals("c") && id.getPath().startsWith("seeds/")) {
                var harvest = tags.get(id.withPath("crops/" + id.getPath().substring("seeds/".length())));
                if (harvest != null) {
                    for (var seed : items) {
                        var candidates = paired.computeIfAbsent(seed.value(), ignored -> new HashSet<>());
                        harvest.forEach(entry -> candidates.add(entry.value()));
                    }
                }
            }
        });
        Map<Item, Item> matches = new LinkedHashMap<>();
        Map<Item, OrganicInfusingRecipe.Cultivation> yields = new HashMap<>();
        var trees = new CropTrees(context, access);
        for (var seed : BuiltInRegistries.ITEM) {
            if (seed == Items.AIR || claimed.contains(seed)) continue;
            var block = seed instanceof BlockItem placed ? placed.getBlock() : null;
            if (!(block instanceof BushBlock) && !(block instanceof CocoaBlock) && !(block instanceof CaveVinesBlock)
                    && !hasGrowthStage(block) && !(seed instanceof SpecialPlantable)
                    && !paired.containsKey(seed) && !families.harvests().containsKey(seed)) continue;
            var name = BuiltInRegistries.ITEM.getKey(seed);
            if (manager.byKey(recipeId(seed)).isPresent()) continue;
            try {
                Item output;
                if (MysticalCropAccess.isProvider(seed) || MysticalCropAccess.isProvider(block)) {
                    output = MysticalCropAccess.harvest(MysticalCropAccess.isProvider(seed) ? seed : block, seed);
                } else if (families.harvests().containsKey(seed)) {
                    output = families.harvests().get(seed);
                } else if (families.fruitBlocks().containsKey(seed)) {
                    output = families.fruitBlocks().get(seed);
                } else {
                    output = pairedHarvest(name, paired.get(seed), tags);
                    if (output == null && block instanceof SaplingBlock) output = trees.harvest(seed, name);
                    if (output == null && block instanceof FungusBlock fungus) output = trees.fungus(fungus);
                    if (output == null && block instanceof MushroomBlock && block.asItem() == seed) output = seed;
                    if ((output == null || output == seed) && block != null) {
                        var mature = MatureCropHarvest.resolve(access, block, seed);
                        if (mature != null) {
                            output = mature.item();
                            mature.cultivation().ifPresent(culture -> yields.put(seed, culture));
                        }
                    }
                }
                if (output == null || output == Items.AIR || BuiltInRegistries.ITEM.getId(output) < 0) continue;
                matches.put(seed, output);
            } catch (RuntimeException | LinkageError ex) {
                LogUtils.getLogger().warn("Skipping unsupported organic crop {}", name, ex);
            }
        }
        // Some packs provide both the seed and its edible harvest as BlockItems for the very
        // same crop. Keep one recipe ID and let JEI rotate the accepted inputs in one slot.
        Map<Item, Item> aliases = new HashMap<>();
        for (var pair : matches.entrySet()) {
            var seed = pair.getKey();
            var harvest = pair.getValue();
            if (harvest != seed && !yields.containsKey(seed) && !yields.containsKey(harvest) && seed instanceof BlockItem a && harvest instanceof BlockItem b && a.getBlock() == b.getBlock()
                    && matches.getOrDefault(harvest, harvest) == harvest && !claimed.contains(harvest)
                    && !families.fruitBlocks().containsKey(seed) && !families.fruitBlocks().containsKey(harvest)
                    && manager.byKey(recipeId(harvest)).isEmpty()) {
                aliases.putIfAbsent(harvest, seed);
            }
        }
        var all = new ArrayList<>(manager.getRecipes());
        int added = 0;
        for (var pair : matches.entrySet()) {
            var seed = pair.getKey();
            if (aliases.containsKey(seed)) continue;
            var harvest = pair.getValue();
            boolean historical = families.fruitBlocks().containsKey(seed);
            var recipe = makeRecipe(SizedIngredient.of(seed, 1), harvest, options, historical, Optional.ofNullable(yields.get(seed)));
            if (aliases.get(harvest) == seed) {
                var grouped = makeRecipe(new SizedIngredient(Ingredient.of(seed, harvest), 1), harvest, options, false, Optional.empty());
                MaterialRecipeHistory.keepDefinition(recipe, grouped);
                recipe = grouped;
            }
            all.add(new RecipeHolder<>(recipeId(seed), recipe));
            if (!historical) added++;
        }
        if (all.size() > manager.getRecipes().size()) manager.replaceRecipes(all);
        LogUtils.getLogger().info("Registered {} automatic organic crop recipes", added);
    }

    private static boolean hasGrowthStage(@Nullable Block block) {
        // Some food crops extend Block directly. Age alone does not award anything: the
        // loot table still has to identify a harvest in the mature state.
        return block != null && block.getStateDefinition().getProperty("age") instanceof IntegerProperty;
    }

    private static OrganicInfusingRecipe makeRecipe(SizedIngredient inputs, Item harvest, Options options, boolean history,
            Optional<OrganicInfusingRecipe.Cultivation> cultivation) {
        return new OrganicInfusingRecipe(inputs, Optional.empty(), SizedFluidIngredient.of(FluidTags.WATER, options.water()),
                harvest.getDefaultInstance(), options.ticks(), options.energy(), !options.retain(), cultivation, options.retain(), history);
    }

    private static ResourceLocation recipeId(Item seed) {
        var name = BuiltInRegistries.ITEM.getKey(seed);
        return key("organic_infusing/automatic/" + name.getNamespace() + "/" + name.getPath());
    }

    @Nullable
    private static Item pairedHarvest(ResourceLocation seed, @Nullable Set<Item> paired,
            Map<ResourceLocation, Collection<Holder<Item>>> tags) {
        if (paired != null) {
            var local = paired.stream().filter(item -> BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(seed.getNamespace())).toList();
            if (local.size() == 1) return local.getFirst();
            if (paired.size() == 1) return paired.iterator().next();
        }
        // Some crops (such as budding tomatoes) change block when they mature. Only use an exact
        // same-mod crop tag member, never an arbitrary first provider from a shared pack tag.
        String stem = seed.getPath().replaceFirst("_seeds?$", "");
        var id = seed.withPath(stem);
        var candidates = tags.get(ResourceLocation.fromNamespaceAndPath("c", "crops/" + stem));
        if (candidates != null) {
            for (var entry : candidates) if (entry.is(id)) return entry.value();
        }
        return null;
    }

    private static ResourceLocation key(String path) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path);
    }
}
