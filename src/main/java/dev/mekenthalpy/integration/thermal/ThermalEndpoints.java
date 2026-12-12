package dev.mekenthalpy.integration.thermal;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

/** Looks up the integration targets after Forge has constructed both registries. */
public final class ThermalEndpoints {
    public static final ResourceLocation REDSTONE_FURNACE = new ResourceLocation("thermal", "machine_furnace");
    public static final ResourceLocation PULVERIZER = new ResourceLocation("thermal", "machine_pulverizer");
    public static final ResourceLocation SAWMILL = new ResourceLocation("thermal", "machine_sawmill");
    public static final ResourceLocation INDUCTION_SMELTER = new ResourceLocation("thermal", "machine_smelter");
    public static final ResourceLocation REFINERY = new ResourceLocation("thermal", "machine_refinery");
    public static final ResourceLocation BOTTLER = new ResourceLocation("thermal", "machine_bottler");
    public static final ResourceLocation CRYSTALLIZER = new ResourceLocation("thermal", "machine_crystallizer");
    public static final ResourceLocation CRUCIBLE = new ResourceLocation("thermal", "machine_crucible");
    public static final ResourceLocation CENTRIFUGE = new ResourceLocation("thermal", "machine_centrifuge");
    public static final ResourceLocation PYROLYZER = new ResourceLocation("thermal", "machine_pyrolyzer");
    public static final ResourceLocation CHILLER = new ResourceLocation("thermal", "machine_chiller");
    public static final ResourceLocation PRESS = new ResourceLocation("thermal", "machine_press");
    public static final ResourceLocation INSOLATOR = new ResourceLocation("thermal", "machine_insolator");
    public static final ResourceLocation BREWER = new ResourceLocation("thermal", "machine_brewer");
    public static final ResourceLocation HARDENED_COMPONENT = new ResourceLocation("thermal", "upgrade_augment_1");
    public static final ResourceLocation STORAGE_COIL = new ResourceLocation("thermal", "rf_coil_storage_augment");
    private static final ResourceLocation SLOT_SEAL = new ResourceLocation("thermal", "slot_seal");
    public static final ResourceLocation ENERGIZED_SMELTER = new ResourceLocation("mekanism", "energized_smelter");
    public static final ResourceLocation CRUSHER = new ResourceLocation("mekanism", "crusher");
    public static final ResourceLocation PRECISION_SAWMILL = new ResourceLocation("mekanism", "precision_sawmill");

    private ThermalEndpoints() {
    }

    public static boolean isSlotSeal(ItemStack stack) {
        return !stack.isEmpty() && SLOT_SEAL.equals(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    public static ItemStack recipeInput(ItemStack stack) {
        return isSlotSeal(stack) ? ItemStack.EMPTY : stack;
    }

    public static boolean available() {
        return ModList.get().isLoaded("thermal_expansion") && ModList.get().isLoaded("thermal")
                && ForgeRegistries.BLOCKS.containsKey(REDSTONE_FURNACE)
                && ForgeRegistries.ITEMS.containsKey(HARDENED_COMPONENT)
                && ForgeRegistries.ITEMS.containsKey(STORAGE_COIL)
                && ForgeRegistries.BLOCKS.containsKey(ENERGIZED_SMELTER);
    }
}
