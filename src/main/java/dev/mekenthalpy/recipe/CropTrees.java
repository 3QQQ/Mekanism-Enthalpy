package dev.mekenthalpy.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.FungusBlock;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.neoforged.neoforge.common.conditions.ICondition;
import org.jetbrains.annotations.Nullable;

/** Resolve once per reload from the current crop tags and the actual trunk and foliage providers. */
final class CropTrees {
    private final RegistryAccess access;
    private final Set<Item> saplings = new HashSet<>();
    private final Set<Item> logs = new HashSet<>();
    private final Set<Item> crops = new HashSet<>();
    private final Map<String, Map<ResourceLocation, Set<Item>>> woodByFoliage = new HashMap<>();

    CropTrees(ICondition.IContext context, RegistryAccess access) {
        this.access = access;
        context.getTag(ItemTags.SAPLINGS).forEach(holder -> saplings.add(holder.value()));
        context.getTag(ItemTags.LOGS).forEach(holder -> logs.add(holder.value()));
        context.getTag(net.minecraft.tags.BlockTags.LOGS).forEach(holder -> logs.add(holder.value().asItem()));
        context.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse("c:crops"))).forEach(holder -> crops.add(holder.value()));
    }

    @Nullable
    Item harvest(Item seed, ResourceLocation name) {
        String path = name.getPath();
        String suffix = path.endsWith("_seedling") ? "_seedling" : path.endsWith("_propagule") ? "_propagule" : "_sapling";
        if (!path.endsWith(suffix) || path.length() <= suffix.length()) return null;
        String stem = path.substring(0, path.length() - suffix.length());
        String fruit = stem.endsWith("_fruit") ? stem.substring(0, stem.length() - "_fruit".length()) : stem;
        if (!fruit.isEmpty() && BuiltInRegistries.BLOCK.containsKey(name.withPath(stem + "_leaves"))) {
            var singular = crop(name.withPath(fruit));
            var plural = crop(name.withPath(fruit.endsWith("y") ? fruit.substring(0, fruit.length() - 1) + "ies" : fruit + "s"));
            if (singular != null && plural != null) return null;
            if (singular != null || plural != null) return singular != null ? singular : plural;
        }
        if (saplings.contains(seed)) {
            var exact = BuiltInRegistries.ITEM.getOptional(name.withPath(stem + "_log")).filter(logs::contains);
            if (exact.isPresent()) return exact.get();
        }
        // With coloured leaves the trunk can belong to another species or even another namespace.
        // Accept only a single proven log for the exact matching foliage, across every tree shape.
        var wood = woodByFoliage.computeIfAbsent(name.getNamespace(), this::readTreeProviders)
                .getOrDefault(name.withPath(stem + "_leaves"), Set.of());
        return wood.size() == 1 ? wood.iterator().next() : null;
    }

    private Map<ResourceLocation, Set<Item>> readTreeProviders(String namespace) {
        Map<ResourceLocation, Set<Item>> results = new HashMap<>();
        var ops = access.createSerializationContext(JsonOps.INSTANCE);
        for (var entry : access.registryOrThrow(Registries.CONFIGURED_FEATURE).entrySet()) {
            if (!namespace.equals(entry.getKey().location().getNamespace())) continue;
            var feature = entry.getValue();
            if (!(feature.config() instanceof TreeConfiguration)
                    && !BuiltInRegistries.FEATURE.getKey(feature.feature()).getPath().contains("tree")) continue;
            var encoded = ConfiguredFeature.DIRECT_CODEC.encodeStart(ops, feature).result().orElse(null);
            if (encoded == null || !encoded.isJsonObject()) continue;
            var config = encoded.getAsJsonObject().get("config");
            if (config == null || !config.isJsonObject()) continue;
            var tree = config.getAsJsonObject();
            var leaves = states(tree, "foliage_provider", "leaves_provider");
            if (leaves.isEmpty()) continue;
            var trunks = states(tree, "trunk_provider", "log_provider");
            for (var leaf : leaves) {
                if (!namespace.equals(leaf.getNamespace())) continue;
                var candidates = results.computeIfAbsent(leaf, ignored -> new HashSet<>());
                for (var trunk : trunks) {
                    var item = BuiltInRegistries.BLOCK.get(trunk).asItem();
                    if (logs.contains(item)) candidates.add(item);
                }
            }
        }
        return results;
    }

    private static Set<ResourceLocation> states(JsonObject config, String usual, String alternate) {
        var element = config.get(config.has(usual) ? usual : alternate);
        if (element == null || !element.isJsonObject()) return Set.of();
        var provider = element.getAsJsonObject();
        Set<ResourceLocation> result = new HashSet<>();
        switch (GsonHelper.getAsString(provider, "type", "")) {
            case "minecraft:simple_state_provider" -> addState(result, provider.get("state"));
            case "minecraft:weighted_state_provider" -> {
                for (var choice : GsonHelper.getAsJsonArray(provider, "entries")) {
                    if (choice.isJsonObject()) addState(result, choice.getAsJsonObject().get("data"));
                }
            }
        }
        return result;
    }

    private static void addState(Set<ResourceLocation> target, @Nullable JsonElement state) {
        if (state == null || !state.isJsonObject()) return;
        var id = ResourceLocation.tryParse(GsonHelper.getAsString(state.getAsJsonObject(), "Name", ""));
        if (id != null) target.add(id);
    }

    @Nullable
    Item fungus(FungusBlock fungus) {
        var json = FungusBlock.CODEC.codec().encodeStart(access.createSerializationContext(JsonOps.INSTANCE), fungus)
                .result().orElse(null);
        if (json == null || !json.isJsonObject() || !json.getAsJsonObject().has("feature")) return null;
        var id = ResourceLocation.tryParse(json.getAsJsonObject().get("feature").getAsString());
        if (id == null) return null;
        var feature = access.registryOrThrow(Registries.CONFIGURED_FEATURE).get(id);
        if (feature == null || !(feature.config() instanceof HugeFungusConfiguration config)) return null;
        var stem = config.stemState.getBlock().asItem();
        return logs.contains(stem) ? stem : null;
    }

    @Nullable
    private Item crop(ResourceLocation id) {
        return BuiltInRegistries.ITEM.getOptional(id).filter(item -> crops.contains(item) || item.components().has(DataComponents.FOOD)).orElse(null);
    }
}
