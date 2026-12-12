package dev.mekenthalpy.integration.thermal.adaptive;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import dev.mekenthalpy.Enthalpy;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

/** All recipe decisions are made during the server resource reload. The resulting recipes use the stock sync packet. */
public record ProcessingRules(boolean enabled, boolean useAlmostUnified, List<String> priority, Set<String> excludedSources,
                              Set<ResourceLocation> excludedItems, Map<String, Integer> costs, int maxRecipes, int maxOperations) {
    static final String CRUSHING = "mekanism_crushing";
    static final String MILLING = "blasting_to_milling";
    static final String BLASTING = "metal_blasting";
    static final String PACKING = "reversible_packing";
    static final String SAWING = "log_sawing";
    static final String MELTING = "tconstruct_melting";
    static final String CASTING = "tconstruct_casting";
    static final String ALLOYS = "alloy_furnace";
    private static final Map<String, Integer> DEFAULTS = Map.of(CRUSHING, 1_280, MILLING, 1_280, BLASTING, 1_920,
            PACKING, 160, SAWING, 1, MELTING, 3_200, CASTING, 500, ALLOYS, 2_000);
    private static final ResourceLocation PATH = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "mekenthalpy/processing_rules.json");
    public static final ProcessingRules DISABLED = new ProcessingRules(false, false, List.of(), Set.of(), Set.of(), Map.of(), 0, 256);

    static ProcessingRules load(ResourceManager resources) throws IOException {
        try (var reader = resources.openAsReader(PATH)) {
            return parse(GsonHelper.parse(reader));
        }
    }

    public static ProcessingRules parse(JsonObject json) {
        checkKeys(json, Set.of("rules", "enabled", "use_almost_unified", "material_priority", "excluded_sources",
                "excluded_items", "max_recipes", "max_operations_per_tick"));
        var groups = GsonHelper.getAsJsonObject(json, "rules", new JsonObject());
        var costs = new HashMap<String, Integer>();
        for (var name : groups.keySet()) {
            if (!DEFAULTS.containsKey(name)) {
                throw new JsonParseException("Unknown adaptive rule " + name);
            }
        }
        for (var entry : DEFAULTS.entrySet()) {
            String name = entry.getKey();
            var group = GsonHelper.getAsJsonObject(groups, name, new JsonObject());
            checkKeys(group, name.equals(SAWING) ? Set.of("enabled") : Set.of("energy", "enabled"));
            if (flag(group, "enabled")) {
                costs.put(name, integer(group, "energy", entry.getValue(), 1, 100_000_000));
            }
        }
        var exclusions = new HashSet<ResourceLocation>();
        for (var id : strings(json, "excluded_items")) {
            exclusions.add(ResourceLocation.parse(id));
        }
        return new ProcessingRules(flag(json, "enabled"),
                flag(json, "use_almost_unified"), strings(json, "material_priority"),
                Set.copyOf(strings(json, "excluded_sources")), Set.copyOf(exclusions), Map.copyOf(costs),
                integer(json, "max_recipes", 4096, 0, 32768), integer(json, "max_operations_per_tick", 256, 1, 4096));
    }

    private static void checkKeys(JsonObject json, Set<String> allowed) {
        for (String key : json.keySet()) {
            if (!allowed.contains(key)) {
                throw new JsonParseException("Unknown processing option " + key);
            }
        }
    }

    private static boolean flag(JsonObject json, String key) {
        if (!json.has(key)) {
            return true;
        }
        if (!json.get(key).isJsonPrimitive() || !json.get(key).getAsJsonPrimitive().isBoolean()) {
            throw new JsonParseException("Expected true or false for " + key);
        }
        return json.get(key).getAsBoolean();
    }

    private static List<String> strings(JsonObject json, String key) {
        var result = new ArrayList<String>();
        if (json.has(key)) {
            for (JsonElement entry : GsonHelper.getAsJsonArray(json, key)) {
                if (!entry.isJsonPrimitive() || !entry.getAsJsonPrimitive().isString()) {
                    throw new JsonParseException("Expected a name in " + key);
                }
                String value = GsonHelper.convertToString(entry, key);
                if (value.isBlank() || !value.equals(value.trim())) {
                    throw new JsonParseException("Invalid entry in " + key);
                }
                if (!result.contains(value)) {
                    result.add(value);
                }
            }
        }
        return List.copyOf(result);
    }

    private static int integer(JsonObject json, String key, int fallback, int min, int max) {
        int n = fallback;
        if (json.has(key)) {
            var field = json.get(key);
            if (!field.isJsonPrimitive() || !field.getAsJsonPrimitive().isNumber()) {
                throw new JsonParseException("Expected an integer for " + key);
            }
            n = field.getAsBigDecimal().intValueExact();
        }
        if (n < min || n > max) {
            throw new JsonParseException(key + " is outside " + min + ".." + max);
        }
        return n;
    }

    public boolean active(String rule) {
        return enabled && costs.containsKey(rule);
    }

    public boolean allows(ResourceLocation source) {
        return !excludedSources.contains(source.getNamespace()) && !excludedSources.contains(source.toString());
    }
}
