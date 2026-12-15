package dev.mekenthalpy.miner;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/** A profile is opt-in. Existing recipes with no matching profile keep fixed quantities. */
public record VeinVariation(List<ResourceLocation> veins, List<Integer> grades, int spread, List<VeinRules.Output> associates) {
    static VeinVariation parse(ResourceLocation id, JsonObject json) {
        var veins = new ArrayList<ResourceLocation>();
        GsonHelper.getAsJsonArray(json, "veins").forEach(v -> veins.add(ResourceLocation.parse(v.getAsString())));
        var grades = new ArrayList<Integer>();
        GsonHelper.getAsJsonArray(json, "grades").forEach(g -> {
            int percent = g.getAsBigDecimal().intValueExact();
            if (percent < 1 || percent > 1000) throw new IllegalArgumentException("Grade outside 1..1000 in " + id);
            grades.add(percent);
        });
        var associates = new ArrayList<VeinRules.Output>();
        if (json.has("associates")) {
            GsonHelper.getAsJsonArray(json, "associates").forEach(v -> associates.add(VeinRules.Output.parse(v.getAsJsonObject())));
        }
        int spread = json.has("spread") ? json.get("spread").getAsBigDecimal().intValueExact() : 0;
        if (veins.isEmpty() || grades.isEmpty() || grades.size() > 256 || spread < 0 || spread > 64 || associates.size() > 16) {
            throw new IllegalArgumentException("Invalid vein profile " + id);
        }
        return new VeinVariation(List.copyOf(veins), List.copyOf(grades), spread, List.copyOf(associates));
    }

    public record Survey(int grade, @Nullable ResourceLocation associate) {}

    Survey choose(long seed, List<VeinRules.Product> options) {
        var random = new Random(seed);
        int grade = grades.get(random.nextInt(grades.size()));
        var associate = options.isEmpty() ? null : options.get(random.nextInt(options.size())).normal().id();
        return new Survey(grade, associate);
    }

    public record Range(int min, int max) {
        static Range fixed(int count) {
            return new Range(count, count);
        }
    }

    public static Range range(int count, int grade, int spread) {
        if (grade == 0 || count == 1) return Range.fixed(count);
        int center = Math.clamp((count * grade + 50) / 100, 1, 1728);
        return new Range(Math.max(1, center - spread), Math.min(1728, center + spread));
    }

    public Range catalogueRange(int count) {
        int low = grades.stream().mapToInt(Integer::intValue).min().orElseThrow();
        int high = grades.stream().mapToInt(Integer::intValue).max().orElseThrow();
        return new Range(range(count, low, spread).min(), range(count, high, spread).max());
    }

    public record Deposit(int grade, int spread, List<VeinRules.Product> products, @Nullable VeinRules.Product associate) {
        public static Deposit fixed(List<VeinRules.Product> products) {
            return new Deposit(0, 0, products, null);
        }

        public Range range(VeinRules.Product product, boolean silk) {
            int count = product.result(silk).count();
            return product.sample() || product == associate ? Range.fixed(count) : VeinVariation.range(count, grade, spread);
        }
    }
}
