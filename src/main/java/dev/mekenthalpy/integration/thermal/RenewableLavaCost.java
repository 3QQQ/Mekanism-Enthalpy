package dev.mekenthalpy.integration.thermal;

import cofh.core.util.helpers.AugmentDataHelper;
import cofh.core.util.helpers.AugmentableHelper;
import cofh.lib.util.constants.NBTTags;
import cofh.thermal.core.common.config.ThermalCoreConfig;
import cofh.thermal.core.util.managers.dynamo.MagmaticFuelManager;
import cofh.thermal.lib.util.managers.SingleFluidFuelManager;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.ThermalFactoryPlan;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;

/** The magmatic dynamo spends fuel in whole ticks and can overrun its last 100 mB charge. */
final class RenewableLavaCost {
    private static final TagKey<Item> RENEWABLE = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "renewable_lava_inputs"));

    private RenewableLavaCost() {
    }

    static long minimum(ItemStack input, ThermalFactoryPlan plan) {
        if (plan.fluid() == null || !input.is(RENEWABLE)) {
            return 0;
        }
        var fuels = MagmaticFuelManager.instance();
        long floor = 0;
        for (var output : plan.fluid().outputs()) {
            if (output.getFluid() != Fluids.LAVA) {
                continue;
            }
            int fuel = fuels.getEnergy(output);
            if (fuel <= 0) {
                continue;
            }
            long guarded = guardedQuantum(fuel, fuels.getBasePower(), ThermalCoreConfig.dynamoAugments);
            // Price fractions proportionally: several outputs can be collected in a single tank.
            int unit = SingleFluidFuelManager.FLUID_FUEL_AMOUNT;
            floor += (guarded * output.getAmount() + unit - 1) / unit;
        }
        return floor;
    }

    static long guardedQuantum(int baseFuel, int basePower, int slots) {
        float fuelMod = attribute("dynamo_fuel_augment", NBTTags.TAG_AUGMENT_DYNAMO_ENERGY);
        float powerMod = attribute("dynamo_output_augment", NBTTags.TAG_AUGMENT_DYNAMO_POWER);
        float integral = Math.max(attribute("upgrade_augment_1", NBTTags.TAG_AUGMENT_BASE_MOD),
                Math.max(attribute("upgrade_augment_2", NBTTags.TAG_AUGMENT_BASE_MOD),
                        attribute("upgrade_augment_3", NBTTags.TAG_AUGMENT_BASE_MOD)));
        float efficiency = 1;
        long bound = 0;
        for (int recovery = 0; recovery <= slots; recovery++) {
            // Thermal multiplies recovery, adds power bonuses and allows one integral component.
            // Ignore the output augment's fuel penalty when bounding the final partial tick.
            int free = slots - recovery;
            float rate = 1 + free * (powerMod - 1);
            if (free > 0) {
                rate = Math.max(rate, integral * (1 + (free - 1) * (powerMod - 1)));
            }
            int charge = Math.round(baseFuel * efficiency);
            int tick = Math.min(charge, Math.max(1, (int) Math.ceil(basePower * (double) rate)));
            bound = Math.max(bound, (long) charge + tick);
            efficiency *= fuelMod;
        }
        return bound;
    }

    private static float attribute(String item, String name) {
        Item entry = ForgeRegistries.ITEMS.getValue(ResourceLocation.fromNamespaceAndPath("thermal", item));
        if (entry == null) {
            return 1;
        }
        var attributes = AugmentDataHelper.getAugmentData(entry.getDefaultInstance());
        float value = attributes == null ? 1 : AugmentableHelper.getAttributeModWithDefault(attributes, name, 1F);
        return Float.isFinite(value) ? Math.max(1, value) : 1;
    }
}
