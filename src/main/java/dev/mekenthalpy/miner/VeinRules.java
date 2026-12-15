package dev.mekenthalpy.miner;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mekenthalpy.Enthalpy;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import mekanism.common.config.MekanismConfig;
import mekanism.common.tags.MekanismTags;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Only the server's successful reload is visible. Every dimension, cost and deposit is supplied by packs. */
public final class VeinRules {
    private static final Map<RecipeManager, VeinRules> ACTIVE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final TagKey<Item> DENIED = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(
            Enthalpy.MOD_ID, "virtual_miner_blacklist"));
    private static final VeinRules EMPTY = new VeinRules(Map.of(), Map.of(), Map.of());
    private final Map<ResourceLocation, Zone> zones;
    private final Map<ResourceLocation, Cost> costs;
    private final Map<ResourceLocation, Vein> veins;
    private final Map<ResourceLocation, VeinVariation> profiles = new HashMap<>();
    private final Map<ResourceLocation, List<Product>> companions = new HashMap<>();
    // The tags of a completed reload are bound by the time the first server query arrives.
    private final Map<ResourceLocation, Optional<List<Product>>> products = new HashMap<>();
    private final Map<ResourceLocation, List<Vein>> eligible = new HashMap<>();

    private VeinRules(Map<ResourceLocation, Zone> zones, Map<ResourceLocation, Cost> costs, Map<ResourceLocation, Vein> veins) {
        this.zones = zones;
        this.costs = costs;
        this.veins = veins;
    }

    public static VeinRules get(ServerLevel level) {
        return ACTIVE.getOrDefault(level.getRecipeManager(), EMPTY);
    }

    static void listen(AddReloadListenerEvent event) {
        var recipes = event.getServerResources().getRecipeManager();
        event.addListener(new SimplePreparableReloadListener<VeinRules>() {
            @Override
            protected VeinRules prepare(ResourceManager manager, ProfilerFiller profiler) {
                return load(manager);
            }

            @Override
            protected void apply(VeinRules data, ResourceManager manager, ProfilerFiller profiler) {
                ACTIVE.put(recipes, data);
            }
        });
    }

    public static VeinRules load(ResourceManager resources) {
        var costs = read(resources, "vein_costs", Cost::parse);
        var veins = read(resources, "veins", Vein::parse);
        var regions = read(resources, "vein_regions", Zone::parse);
        Map<ResourceLocation, Zone> zones = new TreeMap<>();
        for (Zone zone : regions.values()) {
            zones.merge(zone.dimension, zone, (a, b) -> {
                if (a.priority == b.priority) {
                    throw new IllegalArgumentException("Equal vein region priority for " + a.dimension + ": " + a.id + ", " + b.id);
                }
                return a.priority > b.priority ? a : b;
            });
        }
        for (Vein v : veins.values()) {
            if (!costs.containsKey(v.costId)) {
                throw new IllegalArgumentException("Missing vein cost " + v.costId + " for " + v.id);
            }
            if (v.replaces != null) {
                var original = veins.get(v.replaces);
                if (original != null && (original.replaces != null || !original.dimension.equals(v.dimension)
                        || original.base != v.base || original.priority >= v.priority)) {
                    throw new IllegalArgumentException("A replacement must override a lower-priority original in the same layer: " + v.id);
                }
            }
        }
        var result = new VeinRules(Map.copyOf(zones), costs, veins);
        for (var profile : read(resources, "vein_profiles", VeinVariation::parse).values()) {
            for (var id : profile.veins()) {
                if (result.profiles.putIfAbsent(id, profile) != null) {
                    throw new IllegalArgumentException("Multiple profiles for vein " + id);
                }
            }
        }
        return result;
    }

    private static <T> Map<ResourceLocation, T> read(ResourceManager resources, String directory, BiFunction<ResourceLocation, JsonObject, T> parse) {
        var path = FileToIdConverter.json("mekenthalpy/" + directory);
        Map<ResourceLocation, T> out = new TreeMap<>();
        path.listMatchingResources(resources).forEach((file, resource) -> {
            var id = path.fileToId(file);
            try (var reader = resource.openAsReader()) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                if (!GsonHelper.getAsBoolean(json, "enabled", true)) return;
                if (json.has("requires_mod") && !ModList.get().isLoaded(GsonHelper.getAsString(json, "requires_mod"))) return;
                out.put(id, parse.apply(id, json));
            } catch (RuntimeException | IOException e) {
                throw new IllegalArgumentException("Invalid virtual mining rule " + file + " in " + resource.sourcePackId(), e);
            }
        });
        return Collections.unmodifiableMap(out);
    }

    public Zone zone(ServerLevel level) {
        return zones.get(level.dimension().location());
    }

    public static Component display(ResourceLocation id, String name) {
        // Explicit pack labels must also override our existing translations for same-ID replacements.
        return name.isBlank() || name.equals(id.getPath()) ? Component.translatableWithFallback(id.toLanguageKey("vein"), id.getPath())
                : Component.literal(name);
    }

    public Cost cost(ResourceLocation id) {
        return costs.get(id);
    }

    static boolean forbidden(ItemStack stack) {
        return stack.isEmpty() || stack.is(DENIED) || stack.getItem() instanceof BlockItem block
                && block.getBlock().builtInRegistryHolder().is(MekanismTags.Blocks.MINER_BLACKLIST);
    }

    public List<Product> products(Vein vein) {
        return products.computeIfAbsent(vein.id, ignored -> {
            List<Product> result = new ArrayList<>();
            for (Output output : vein.outputs) {
                var resolved = output.resolve();
                if (resolved == null) return Optional.empty();
                result.add(resolved);
            }
            return Optional.of(List.copyOf(result));
        }).orElse(List.of());
    }

    public VeinVariation profile(Vein vein) {
        return vein.base() ? null : profiles.get(vein.id());
    }

    public List<Product> associates(Vein vein) {
        return companions.computeIfAbsent(vein.id(), ignored -> {
            var profile = profile(vein);
            var base = products(vein);
            if (profile == null || base.size() >= 27) return List.of();
            var seen = new java.util.HashSet<ResourceLocation>();
            for (var product : base) {
                seen.add(product.normal().id());
                seen.add(product.precise().id());
            }
            var result = new ArrayList<Product>();
            for (var output : profile.associates()) {
                var candidate = output.resolve();
                if (candidate == null || seen.contains(candidate.normal().id()) || seen.contains(candidate.precise().id())) continue;
                seen.add(candidate.normal().id());
                seen.add(candidate.precise().id());
                result.add(candidate);
            }
            return List.copyOf(result);
        });
    }

    public List<Vein> available(Zone zone) {
        return eligible.computeIfAbsent(zone.dimension, dimension -> {
            Map<ResourceLocation, Vein> choices = new TreeMap<>();
            for (Vein v : veins.values()) {
                if (!dimension.equals(v.dimension) || v.priority < zone.minPriority || products(v).isEmpty()) continue;
                if (v.replaces == null) {
                    choices.put(v.id, v);
                }
            }
            for (Vein v : veins.values()) {
                if (v.replaces == null || !dimension.equals(v.dimension) || !zone.allowVariants || v.priority < zone.minPriority) continue;
                if (veins.containsKey(v.replaces) && !products(v).isEmpty()) {
                    choices.merge(v.replaces, v, (a, b) -> a.priority >= b.priority ? a : b);
                }
            }
            return List.copyOf(choices.values());
        });
    }

    /** A disabled or missing persisted ID must never silently draw another deposit. */
    public Vein existing(Zone zone, ResourceLocation id) {
        var v = veins.get(id);
        if (v == null || !v.dimension.equals(zone.dimension) || v.priority < zone.minPriority
                || v.replaces != null && (!zone.allowVariants || !veins.containsKey(v.replaces)) || products(v).isEmpty()) return null;
        return v;
    }

    public Vein choose(Zone zone, ServerLevel level, int regionX, int regionZ, long salt, boolean base) {
        var pool = available(zone);
        if (base) {
            return pool.stream().filter(Vein::base).max(Comparator.comparingInt(Vein::priority)).orElse(null);
        }
        int width = VeinLedger.get(level).width(zone);
        int centerX = regionX * width + width / 2;
        int centerZ = regionZ * width + width / 2;
        var source = level.getChunkSource();
        // Query the generator, never level.getBiome() or getChunk() at a remote site.
        var biome = source.getGenerator().getBiomeSource().getNoiseBiome(QuartPos.fromBlock(centerX),
                QuartPos.fromBlock(Math.clamp(zone.sampleY, level.getMinBuildHeight(), level.getMaxBuildHeight() - 1)),
                QuartPos.fromBlock(centerZ), source.randomState().sampler());
        long total = 0;
        for (Vein candidate : pool) total += candidate.weight(biome, zone);
        if (total == 0) return null;
        long seed = salt ^ (regionX * 0x9E3779B97F4A7C15L) ^ (regionZ * 0xC2B2AE3D27D4EB4FL) ^ zone.dimension.toString().hashCode();
        long pick = new Random(seed).nextLong(total);
        for (Vein candidate : pool) {
            pick -= candidate.weight(biome, zone);
            if (pick < 0) return candidate;
        }
        throw new IllegalStateException("Unreachable empty mining pool");
    }

    public record Zone(ResourceLocation id, ResourceLocation dimension, int priority, List<ResourceLocation> providers, int regionChunks, int sampleY, int richCapacity, int legacyRichCapacity,
                       int rechargeTicks, int richMultiplier, int biomeMultiplier, boolean allowRemote, boolean allowCrossDimension,
                       boolean allowVariants, int minPriority, ResourceLocation ieCost, boolean requireCore, boolean ieRegion) {
        static Zone parse(ResourceLocation id, JsonObject o) {
            return new Zone(id, key(o, "dimension"), integer(o, "priority", 0, -1_000_000, 1_000_000),
                    VeinSources.configured(o),
                    integer(o, "region_chunks", 4, 1, 128),
                    integer(o, "sample_y", 64, -2048, 2047), integer(o, "rich_capacity", 4096, 0, 1_000_000),
                    integer(o, "legacy_rich_capacity", 0, 0, 1_000_000),
                    integer(o, "recharge_ticks", 1200, 1, 100_000_000), integer(o, "rich_multiplier", 2, 1, 8),
                    integer(o, "biome_multiplier", 2, 1, 1000), GsonHelper.getAsBoolean(o, "allow_remote", true),
                    GsonHelper.getAsBoolean(o, "allow_cross_dimension", true), GsonHelper.getAsBoolean(o, "allow_variants", false),
                    integer(o, "min_priority", -1_000_000, -1_000_000, 1_000_000),
                    ResourceLocation.parse(GsonHelper.getAsString(o, "ie_cost", "mekenthalpy:ie")),
                    GsonHelper.getAsBoolean(o, "require_core", true), GsonHelper.getAsBoolean(o, "ie_region", false));
        }
    }

    public record Cost(int ticks, long joules, long minimum, double same, double cross, double referenceRate, int silkOverride,
                       int speedMultiplier) {
        public Cost(int ticks, long joules, long minimum, double same, double cross, double referenceRate, int silkOverride) {
            this(ticks, joules, minimum, same, cross, referenceRate, silkOverride, 1);
        }

        public int displayTicks() {
            return Math.ceilDiv(ticks, speedMultiplier);
        }

        public int silkMultiplier() {
            return silkOverride == 0 ? MekanismConfig.general.minerSilkMultiplier.get() : silkOverride;
        }

        static Cost parse(ResourceLocation id, JsonObject o) {
            long energy = positive(o, "joules");
            long minimum = o.has("minimum_joules") ? positive(o, "minimum_joules") : 1;
            if (minimum > energy) throw new IllegalArgumentException("minimum_joules exceeds joules");
            return new Cost(integer(o, "ticks", 0, 1, 10_000_000), energy, minimum,
                    number(o, "same_dimension", 1.5), number(o, "cross_dimension", 2), number(o, "reference_rate", 4),
                    o.has("silk_multiplier") ? integer(o, "silk_multiplier", 0, 1, Integer.MAX_VALUE) : 0,
                    integer(o, "speed_multiplier", 1, 1, 1024));
        }
    }

    public record Vein(ResourceLocation id, ResourceLocation dimension, String name, ResourceLocation costId, boolean base,
                       int weight, int priority, List<String> biomes, ResourceLocation replaces, List<Output> outputs) {
        static Vein parse(ResourceLocation id, JsonObject o) {
            List<Output> outputs = new ArrayList<>();
            GsonHelper.getAsJsonArray(o, "outputs").forEach(e -> outputs.add(Output.parse(e.getAsJsonObject())));
            if (outputs.isEmpty() || outputs.size() > 27) throw new IllegalArgumentException("Expected 1 to 27 outputs");
            List<String> biomes = new ArrayList<>();
            if (o.has("favored_biomes")) {
                GsonHelper.getAsJsonArray(o, "favored_biomes").forEach(e -> {
                    var b = e.getAsString();
                    ResourceLocation.parse(b.startsWith("#") ? b.substring(1) : b);
                    biomes.add(b);
                });
            }
            var name = GsonHelper.getAsString(o, "name", id.getPath());
            if (name.isBlank() || name.length() > 128) throw new IllegalArgumentException("Invalid name");
            return new Vein(id, key(o, "dimension"), name, key(o, "cost"), GsonHelper.getAsBoolean(o, "base", false),
                    integer(o, "weight", 1, 1, 1_000_000), integer(o, "priority", 0, -1_000_000, 1_000_000), List.copyOf(biomes),
                    o.has("replaces") ? key(o, "replaces") : null, List.copyOf(outputs));
        }

        long weight(Holder<Biome> biome, Zone zone) {
            if (base) return 0;
            for (var b : biomes) {
                if (b.startsWith("#") ? biome.is(TagKey.create(Registries.BIOME, ResourceLocation.parse(b.substring(1))))
                        : biome.is(ResourceLocation.parse(b))) return (long) weight * zone.biomeMultiplier;
            }
            return weight;
        }

        public Component displayName() {
            return display(id, name);
        }
    }

    /** Automatic conversion is limited to declared ore sources. A pack can opt out or provide a precise block/count. */
    public record Silk(boolean automatic, ResourceLocation item, int count) {
        static Silk parse(JsonObject output, int normalCount) {
            if (!output.has("silk")) return new Silk(true, null, normalCount);
            var element = output.get("silk");
            if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean()) {
                return element.getAsBoolean() ? new Silk(false, null, normalCount) : null;
            }
            var definition = element.getAsJsonObject();
            return new Silk(false, optional(definition, "item"), integer(definition, "count", normalCount, 1, 1728));
        }

        Material resolve(Block origin, Material normal) {
            if (automatic && !origin.builtInRegistryHolder().is(Tags.Blocks.ORES)) return normal;
            Item result = item == null ? origin.asItem() : BuiltInRegistries.ITEM.getOptional(item).orElse(Items.AIR);
            // Never create air, a technical block without an item, or a forbidden output.
            if (!(result instanceof BlockItem) || forbidden(new ItemStack(result))) return normal;
            return new Material(result, count);
        }
    }

    public record Output(ResourceLocation item, ResourceLocation tag, int count, ResourceLocation source,
                         ResourceLocation sourceTag, boolean sample, Silk silk) {
        static Output parse(JsonObject obj) {
            if (!obj.has("item") && !obj.has("tag")) throw new IllegalArgumentException("Missing output item or tag");
            int count = integer(obj, "count", 1, 1, 1728);
            return new Output(optional(obj, "item"), optional(obj, "tag"), count,
                    optional(obj, "source"), optional(obj, "source_tag"), GsonHelper.getAsBoolean(obj, "sample", false),
                    Silk.parse(obj, count));
        }

        Product resolve() {
            var items = BuiltInRegistries.ITEM;
            Item choice = item == null ? null : items.getOptional(item).orElse(null);
            if (tag != null) {
                var key = TagKey.create(Registries.ITEM, tag);
                var members = items.getTag(key);
                if (members.isPresent() && members.get().size() > 0 && (choice == null || !choice.builtInRegistryHolder().is(key))) {
                    choice = members.get().stream().map(Holder::value).min(Comparator.comparing(items::getKey)).orElse(null);
                }
            }
            if (choice == null || choice == Items.AIR || forbidden(new ItemStack(choice))) return null;
            Block origin = source == null ? Block.byItem(choice) : BuiltInRegistries.BLOCK.getOptional(source).orElse(null);
            if (origin == null || origin == Blocks.AIR && source != null || origin.builtInRegistryHolder().is(MekanismTags.Blocks.MINER_BLACKLIST)) return null;
            var normal = new Material(choice, count);
            var precise = silk == null ? normal : silk.resolve(origin, normal);
            return new Product(normal, precise, origin, sourceTag == null ? null : TagKey.create(Registries.BLOCK, sourceTag), sample);
        }
    }

    public record Material(Item item, int count) {
        public ResourceLocation id() {
            return BuiltInRegistries.ITEM.getKey(item);
        }

        public ItemStack stack() {
            return new ItemStack(item, count);
        }
    }

    public record Product(Material normal, Material precise, Block source, TagKey<Block> sourceTag, boolean sample) {
        public boolean canSilk() {
            return !normal.equals(precise);
        }

        public Material result(boolean silk) {
            return silk ? precise : normal;
        }
    }

    private static ResourceLocation key(JsonObject obj, String key) {
        return ResourceLocation.parse(GsonHelper.getAsString(obj, key));
    }

    private static ResourceLocation optional(JsonObject obj, String key) {
        return obj.has(key) ? key(obj, key) : null;
    }

    private static int integer(JsonObject obj, String key, int fallback, int min, int max) {
        int value = obj.has(key) ? obj.getAsJsonPrimitive(key).getAsBigDecimal().intValueExact() : fallback;
        if (value < min || value > max) throw new IllegalArgumentException(key + " must be " + min + ".." + max);
        return value;
    }

    private static long positive(JsonObject obj, String key) {
        long value = obj.getAsJsonPrimitive(key).getAsBigDecimal().longValueExact();
        if (value <= 0 || value > 1_000_000_000_000L) throw new IllegalArgumentException("Invalid " + key);
        return value;
    }

    private static double number(JsonObject obj, String key, double fallback) {
        double value = GsonHelper.getAsDouble(obj, key, fallback);
        if (!Double.isFinite(value) || value <= 0 || value > 1024) throw new IllegalArgumentException("Invalid " + key);
        return value;
    }
}
