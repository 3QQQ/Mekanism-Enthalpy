package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.HigherFactories;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EnthalpyCreativeTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Enthalpy.MOD_ID);
    private static final Map<String, Integer> FRONT = frontOrder();

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.mekenthalpy.main"))
                .icon(() -> new ItemStack(SolidProcessorBlocks.Variant.PRESS.block()))
                .displayItems((parameters, output) -> BuiltInRegistries.ITEM.entrySet().stream()
                        .filter(entry -> entry.getKey().location().getNamespace().equals(Enthalpy.MOD_ID))
                        .sorted(Comparator.comparingInt(
                                        (Map.Entry<ResourceKey<Item>, Item> entry) -> order(entry.getKey().location().getPath()))
                                .thenComparing(entry -> entry.getKey().location().getPath()))
                        .forEach(entry -> output.accept(entry.getValue())))
                .build());
    }

    private EnthalpyCreativeTab() {
    }

    private static Map<String, Integer> frontOrder() {
        var order = new LinkedHashMap<String, Integer>();
        for (String id : List.of("rock_melter/rock_melting", "induction_reclaimer/metal_reclaiming", "pulverizer/pulverizing",
                "wet_sieve/wet_sieving", "centrifuge/centrifuging", "mechanical_press/pressing", "pyrolyzer/pyrolyzing",
                "cold_former/cold_forming", "fractionator/fractionating", "fluid_transposer/fluid_transposing",
                "brine_crystallizer/crystallizing", "organic_infuser/organic_infusing", "potion_brewer/brewing")) {
            var family = id.split("/");
            order.put(family[0], order.size());
            for (String tier : List.of("basic", "advanced", "elite", "ultimate")) {
                order.put(tier + "_" + family[1] + "_factory", order.size());
            }
            for (var tier : HigherFactories.Tier.values()) {
                order.put(tier.prefix() + "_" + family[1] + "_factory", order.size());
            }
        }
        for (String id : List.of("combustion_dynamo", "steam_dynamo", "lava_dynamo", "liquid_fuel_dynamo", "reactant_dynamo", "thermal_mediator", "food_dynamo", "gem_dynamo",
                "coin_dynamo", "disenchantment_dynamo", "material_buffer", "dual_reservoir", "energy_limiter", "fluid_valve",
                "fluid_servo", "fluid_turbo_servo", "item_duct", "fluid_duct", "energy_duct", "cryo_energy_duct", "redstone_relay", "glowstone_illuminator", "lumium_lamp",
                "signalum_item_duct", "signalum_fluid_duct", "duct_distributor", "duct_servo",
                "duct_turbo_servo", "duct_retriever", "duct_regulator", "duct_cap", "duct_cover",
                "viaduct", "express_viaduct", "viaduct_station", "plate_link", "signal_plate", "impulse_plate",
                "shift_plate", "charge_plate", "traction_plate", "teleport_plate", "charge_bench", "tinker_bench",
                "autonomous_activator", "terrain_breaker", "creature_encapsulator", "capture_capsule",
                "creature_processing_augment", "arcane_ensorcellator", "fluid_fabricator",
                "flux_transfuser", "fluivac", "flux_chiller", "flux_igniter", "heatproof_sponge", "arboreal_extractor",
                "aqueous_accumulator", "igneous_extruder", "hive_hopper", "aquatic_entangler", "batch_composter",
                "phyto_soil_infuser", "vacuumulator", "nullifier", "decoctive_diffuser", "insightful_condenser",
                "vein_prospector", "processing_packaged_core", "hardened_integral_component", "reinforced_integral_component", "resonant_integral_component",
                "atomic_integral_component", "antimatter_integral_component")) {
            order.put(id, order.size());
        }
        return Map.copyOf(order);
    }

    private static int order(String path) {
        var position = FRONT.get(path);
        if (position != null) {
            return position;
        }
        int remaining = FRONT.size();
        if (path.endsWith("_augment")) {
            return remaining;
        }
        if (path.endsWith("_die") || path.endsWith("_mold") || path.endsWith("_cast") || path.equals("slot_seal")) {
            return remaining + 1;
        }
        if (path.endsWith("_rail") || path.endsWith("_minecart") || path.contains("loader") || path.startsWith("rail_")) {
            return remaining + 2;
        }
        if (path.startsWith("flux_") || path.startsWith("portable_") || path.endsWith("_satchel")
                || path.endsWith("_watering_can") || path.endsWith("_quiver")) {
            return remaining + 3;
        }
        if (path.endsWith("_ore") || path.startsWith("deepslate_") || path.startsWith("raw_")
                || path.endsWith("_ingot") || path.endsWith("_nugget") || path.endsWith("_dust")
                || path.endsWith("_plate") || path.endsWith("_gear") || path.endsWith("_coin") || path.endsWith("_bucket")) {
            return remaining + 4;
        }
        if (path.endsWith("_seeds") || path.startsWith("cooked_") || path.endsWith("_stew") || path.endsWith("_cake")) {
            return remaining + 5;
        }
        return remaining + 6;
    }

    public static void register(IEventBus bus) {
        TABS.register(bus);
    }
}
