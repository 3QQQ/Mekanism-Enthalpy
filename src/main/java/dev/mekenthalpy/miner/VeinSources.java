package dev.mekenthalpy.miner;

import com.google.gson.JsonObject;
import dev.mekenthalpy.api.mining.VeinSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/** Only the server resolves providers. Clients can request the next entry, never supply a provider or position. */
public final class VeinSources {
    public static final ResourceLocation MKE = ResourceLocation.parse("mekenthalpy:mke");
    public static final ResourceLocation IE = ResourceLocation.parse("mekenthalpy:ie");
    private static final List<ResourceLocation> NETWORK_IDS = new CopyOnWriteArrayList<>(List.of(MKE, IE));
    private static final Set<ResourceLocation> WARNED = ConcurrentHashMap.newKeySet();
    private static final ConcurrentMap<ResourceLocation, VeinSource> EXTERNAL = new ConcurrentHashMap<>();

    static {
        EXTERNAL.put(IE, new ImmersiveVeins());
    }

    private VeinSources() {}

    /** Register a stateless adapter during common setup, using your mod's namespace. */
    public static synchronized void register(ResourceLocation id, VeinSource source) {
        if (id.getNamespace().equals("mekenthalpy") || EXTERNAL.putIfAbsent(id, Objects.requireNonNull(source)) != null) {
            throw new IllegalArgumentException("Reserved or duplicate vein provider: " + id);
        }
        NETWORK_IDS.add(id);
    }

    static int number(ResourceLocation id) {
        return NETWORK_IDS.indexOf(id);
    }

    @Nullable
    static ResourceLocation registered(int number) {
        return number >= 0 && number < NETWORK_IDS.size() ? NETWORK_IDS.get(number) : null;
    }

    static ResourceLocation id(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "mke" -> MKE;
            case "ie" -> IE;
            default -> {
                if (!value.contains(":")) throw new IllegalArgumentException("Unknown vein provider: " + value);
                yield ResourceLocation.parse(value);
            }
        };
    }

    // Preserve pre-selector bindings, pending orders and their contract hashes.
    static String key(ResourceLocation id) {
        return MKE.equals(id) ? "MKE" : IE.equals(id) ? "IE" : id.toString();
    }

    static List<ResourceLocation> configured(JsonObject json) {
        if (json.has("providers")) {
            if (json.has("provider")) throw new IllegalArgumentException("Choose either provider or providers");
            List<ResourceLocation> choices = new ArrayList<>();
            for (var value : GsonHelper.getAsJsonArray(json, "providers")) {
                var id = id(GsonHelper.convertToString(value, "provider"));
                if (choices.contains(id)) throw new IllegalArgumentException("Repeated vein provider " + id);
                choices.add(id);
            }
            if (choices.isEmpty()) throw new IllegalArgumentException("Use provider off to disable a region");
            return List.copyOf(choices);
        }
        var value = GsonHelper.getAsString(json, "provider", "mke");
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "auto" -> List.of(MKE, IE);
            case "off" -> List.of();
            default -> List.of(id(value));
        };
    }

    static List<ResourceLocation> available(ServerLevel level, VeinRules.Zone zone) {
        var rules = VeinRules.get(level);
        List<ResourceLocation> result = new ArrayList<>();
        for (var id : zone.providers()) {
            if (id.equals(MKE)) {
                if (!rules.available(zone).isEmpty()) result.add(id);
            } else {
                var adapter = EXTERNAL.get(id);
                try {
                    if (adapter != null && adapter.available(level) && rules.cost(costId(id, zone)) != null) result.add(id);
                } catch (RuntimeException | LinkageError error) {
                    report(id, error);
                }
            }
        }
        return List.copyOf(result);
    }

    static void report(ResourceLocation id, Throwable error) {
        if (WARNED.add(id)) com.mojang.logging.LogUtils.getLogger().warn("Pausing vein source {}", id, error);
    }

    static ResourceLocation costId(ResourceLocation id, VeinRules.Zone zone) {
        return IE.equals(id) ? zone.ieCost() : EXTERNAL.get(id).costId();
    }

    static ResourceLocation next(List<ResourceLocation> choices, ResourceLocation current) {
        return choices.get((choices.indexOf(current) + 1) % choices.size());
    }

    static boolean core(ResourceLocation id, VeinRules.Zone zone) {
        return IE.equals(id) && zone.requireCore();
    }

    static boolean regional(ResourceLocation id, VeinRules.Zone zone) {
        return !IE.equals(id) || zone.ieRegion() && !zone.requireCore();
    }

    @Nullable
    static BlockPos locate(ServerLevel world, BlockPos origin, ResourceLocation id, VeinRules.Zone zone) {
        if (MKE.equals(id) || !regional(id, zone)) return origin;
        var anchor = EXTERNAL.get(id).locate(world, origin, VeinLedger.get(world).width(zone));
        return anchor == null ? null : anchor.immutable();
    }

    static boolean validColumn(ServerLevel world, BlockPos origin, BlockPos anchor, ResourceLocation id, VeinRules.Zone zone) {
        return origin.equals(anchor) || !MKE.equals(id) && regional(id, zone)
                && origin.getY() == anchor.getY() && VeinLedger.Region.at(world, origin).equals(VeinLedger.Region.at(world, anchor));
    }

    @Nullable
    static VeinSource.Site lookup(ResourceLocation id, ServerLevel level, BlockPos pos) {
        return EXTERNAL.get(id).lookup(level, pos);
    }

    static boolean allowedDrops(VeinSource.Site site) {
        return !site.outcomes().isEmpty() && site.outcomes().stream().allMatch(outcome ->
                outcome.size() <= 27 && outcome.stream().noneMatch(VeinRules::forbidden));
    }

    public static MutableComponent location(String dimension, String coordinates) {
        var id = ResourceLocation.tryParse(dimension);
        var name = id == null ? Component.literal(dimension)
                : Component.translatableWithFallback(id.toLanguageKey("miner_dimension"), dimension);
        return name.append(" · ").append(coordinates);
    }

    public static Component title(ResourceLocation id) {
        return Component.translatableWithFallback(id.toLanguageKey("vein_source"), id.toString());
    }

    public static Component deposit(ResourceLocation provider, ResourceLocation mineral, String label) {
        if (IE.equals(provider)) return VirtualMining.mineralName(mineral);
        return VeinRules.display(mineral, label);
    }
}
