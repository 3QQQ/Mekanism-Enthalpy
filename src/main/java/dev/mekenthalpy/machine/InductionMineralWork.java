package dev.mekenthalpy.machine;

import dev.mekenthalpy.recipe.ElementalRecipe;
import dev.mekenthalpy.recipe.InductionCatalystRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.MetalReclaimingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;

record InductionMineralWork(int primary, boolean secondary, boolean tailings, boolean extraTailings, boolean consumeCatalyst,
                            ResourceLocation catalystId, String catalystSignature, int catalystEnergyMultiplier, Boost boost) {
    private static final int SCALE = MachineUpgrades.MAX_CHANCE;

    static long energy(long base, InductionCatalystRecipe catalyst) {
        return catalyst == null ? base : Math.max(1, Math.round(base * (catalyst.energy() / (double) SCALE)));
    }

    // Paid once per lane. Keep the multipliers with its existing roll even if the
    // augment is removed, the fluid runs out or a data pack is replaced mid-batch.
    record Boost(int primary, int secondary, int energy) {
        static final Boost NONE = new Boost(SCALE, SCALE, SCALE);

        static Boost of(ElementalRecipe recipe) {
            return new Boost(recipe.primary(), recipe.secondary(), recipe.energy());
        }

        static Boost read(CompoundTag tag) {
            return !tag.contains("element_primary") ? NONE : new Boost(
                    Math.clamp(tag.getInt("element_primary"), SCALE, 4 * SCALE),
                    Math.clamp(tag.getInt("element_secondary"), SCALE, 4 * SCALE),
                    Math.clamp(tag.getInt("element_energy"), SCALE, 4 * SCALE));
        }
    }

    static Plan plan(MetalReclaimingRecipe recipe, MetalReclaimingRecipe.MineralYield mineral,
                     InductionCatalystRecipe catalyst, MachineUpgrades.Stats stats) {
        int guaranteed = mineral.primaryGuaranteed() ? recipe.result().getCount() * SCALE : 0;
        int primary = guaranteed + mineral.primaryBonus();
        if (catalyst != null && !mineral.primaryLocked()) {
            primary = factor(primary, catalyst.primary());
        }
        primary = Math.clamp(primary, mineral.primaryGuaranteed() ? SCALE : 0, recipe.result().getMaxStackSize() * SCALE);
        return new Plan(primary, chance(recipe.byproduct().orElse(null), catalyst, stats),
                chance(mineral.tailings().orElse(null), catalyst, stats),
                chance(mineral.extraTailings().orElse(null), catalyst, stats));
    }

    private static int chance(MetalReclaimingRecipe.Byproduct output, InductionCatalystRecipe catalyst, MachineUpgrades.Stats stats) {
        if (output == null || output.chance() == 0) {
            return 0;
        }
        int chance = output.allowSorting() ? stats.byproductChance(output.chance()) : output.chance();
        return catalyst == null || output.catalystLocked() ? chance
                : Math.min(SCALE, Math.max(catalyst.minimumChance(), factor(chance, catalyst.secondary())));
    }

    private static int factor(int amount, int multiplier) {
        return (int) ((long) amount * multiplier / SCALE);
    }

    record Plan(int primary, int secondaryChance, int tailingsChance, int extraTailingsChance) {
        Plan boosted(Boost boost, int limit) {
            if (boost.equals(Boost.NONE)) return this;
            return new Plan(Math.min(limit * SCALE, factor(primary, boost.primary)),
                    Math.min(SCALE, factor(secondaryChance, boost.secondary)),
                    Math.min(SCALE, factor(tailingsChance, boost.secondary)),
                    Math.min(SCALE, factor(extraTailingsChance, boost.secondary)));
        }

        int minPrimary() {
            return primary / SCALE;
        }

        int maxPrimary() {
            return Math.ceilDiv(primary, SCALE);
        }

        InductionMineralWork sample(RandomSource random, MachineRecipeIndex.Entry<InductionCatalystRecipe> catalyst, MachineUpgrades.Stats stats, Boost boost) {
            int count = primary / SCALE + (random.nextInt(SCALE) < primary % SCALE ? 1 : 0);
            boolean secondary = random.nextInt(SCALE) < secondaryChance;
            boolean tailings = random.nextInt(SCALE) < tailingsChance;
            boolean extra = extraTailingsChance > 0 && random.nextInt(SCALE) < extraTailingsChance;
            return catalyst == null
                    ? new InductionMineralWork(count, secondary, tailings, extra, false, null, "", SCALE, boost)
                    : new InductionMineralWork(count, secondary, tailings, extra,
                            random.nextInt(SCALE) < stats.catalystUseChance(catalyst.holder().value().useChance()),
                            catalyst.holder().id(), catalyst.signature(), stats.catalystEnergyMultiplier(), boost);
        }
    }

    CompoundTag save() {
        var stored = new CompoundTag();
        stored.putInt("primary", primary);
        if (!boost.equals(Boost.NONE)) {
            stored.putInt("element_primary", boost.primary);
            stored.putInt("element_secondary", boost.secondary);
            stored.putInt("element_energy", boost.energy);
        }
        stored.putBoolean("secondary", secondary);
        stored.putBoolean("tailings", tailings);
        if (extraTailings) {
            stored.putBoolean("extra_tailings", true);
        }
        stored.putBoolean("consume_catalyst", consumeCatalyst);
        if (catalystId != null) {
            stored.putString("catalyst", catalystId.toString());
            stored.putString("catalyst_signature", catalystSignature);
            if (catalystEnergyMultiplier != SCALE) {
                stored.putInt("catalyst_energy_multiplier", catalystEnergyMultiplier);
            }
        }
        return stored;
    }

    static InductionMineralWork load(CompoundTag stored) {
        int count = stored.getInt("primary");
        boolean hasCatalyst = stored.contains("catalyst", Tag.TAG_STRING);
        var catalyst = hasCatalyst ? ResourceLocation.tryParse(stored.getString("catalyst")) : null;
        String signature = stored.getString("catalyst_signature");
        boolean consume = stored.getBoolean("consume_catalyst");
        if (!stored.contains("primary", Tag.TAG_INT) || count < 0 || count > 99
                || hasCatalyst && (catalyst == null || signature.isEmpty())
                || consume && catalyst == null) {
            return null;
        }
        return new InductionMineralWork(count, stored.getBoolean("secondary"), stored.getBoolean("tailings"),
                stored.getBoolean("extra_tailings"), consume, catalyst, signature,
                catalyst == null ? SCALE : Math.clamp(stored.getInt("catalyst_energy_multiplier"), SCALE, 4 * SCALE), Boost.read(stored));
    }
}
