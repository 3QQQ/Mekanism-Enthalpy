package dev.mekenthalpy.integration.thermal;

import dev.mekenthalpy.Enthalpy;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/** A component occupies socket zero. Augments can be placed in any unlocked socket. */
public enum MekThermalPart {
    HARDENED(ThermalEndpoints.HARDENED_COMPONENT, 1),
    REINFORCED(thermal("upgrade_augment_2"), 2),
    RESONANT(thermal("upgrade_augment_3"), 3),
    ATOMIC(new ResourceLocation(Enthalpy.MOD_ID, "atomic_integral_component"), 4),
    ANTIMATTER(new ResourceLocation(Enthalpy.MOD_ID, "antimatter_integral_component"), 5),
    STORAGE_COIL(ThermalEndpoints.STORAGE_COIL, 0),
    BALANCED_COIL(thermal("rf_coil_augment"), 0),
    TRANSFER_COIL(thermal("rf_coil_xfer_augment"), 0),
    EFFICIENCY(thermal("machine_efficiency_augment"), 0),
    SPEED(thermal("machine_speed_augment"), 0),
    BULK(new ResourceLocation(Enthalpy.MOD_ID, "bulk_ejection_augment"), 0),
    ITEM_FILTER(thermal("item_filter_augment"), 0),
    FLUID_FILTER(thermal("fluid_filter_augment"), 0),
    EXPORT(thermal("dynamo_output_augment"), 0),
    FUEL_RECOVERY(thermal("dynamo_fuel_augment"), 0),
    THROTTLE(thermal("dynamo_throttle_augment"), 0),
    GENERATION_EFFICIENCY(new ResourceLocation(Enthalpy.MOD_ID, "generator_efficiency_augment"), 0),
    RENEWABLE(new ResourceLocation(Enthalpy.MOD_ID, "renewable_generation_augment"), 0),
    GAS_BURN(new ResourceLocation(Enthalpy.MOD_ID, "gas_burn_rate_augment"), 0),
    MOONLIGHT(new ResourceLocation(Enthalpy.MOD_ID, "moonlight_generation_augment"), 0),
    FLUID_BUFFER(thermal("fluid_tank_augment"), 0),
    CHEMICAL_BUFFER(new ResourceLocation(Enthalpy.MOD_ID, "chemical_capacity_augment"), 0),
    FACTORY_BUFFER(new ResourceLocation(Enthalpy.MOD_ID, "factory_energy_capacity_augment"), 0),
    SAWDUST(new ResourceLocation(Enthalpy.MOD_ID, "sawdust_recovery_augment"), 0);

    private static final Map<ResourceLocation, MekThermalPart> TYPES = new HashMap<>();
    static {
        for (var part : values()) {
            TYPES.put(part.itemId, part);
        }
    }

    private final ResourceLocation itemId;
    private final int tier;

    MekThermalPart(ResourceLocation itemId, int tier) {
        this.itemId = itemId;
        this.tier = tier;
    }

    private static ResourceLocation thermal(String path) {
        return new ResourceLocation("thermal", path);
    }

    public boolean isComponent() {
        return tier > 0;
    }

    public boolean isCoil() {
        return this == STORAGE_COIL || this == BALANCED_COIL || this == TRANSFER_COIL;
    }

    public int limit() {
        return this == EFFICIENCY || this == SPEED || this == FUEL_RECOVERY ? 4 : 1;
    }

    public ResourceLocation id() {
        return itemId;
    }

    public int tier() {
        return tier;
    }

    public ItemStack stack() {
        return ForgeRegistries.ITEMS.containsKey(itemId) ? new ItemStack(ForgeRegistries.ITEMS.getValue(itemId)) : ItemStack.EMPTY;
    }

    public static MekThermalPart forStack(ItemStack stack) {
        return stack.isEmpty() ? null : TYPES.get(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public static boolean isComponent(ItemStack stack) {
        var part = forStack(stack);
        return part != null && part.isComponent();
    }
}
