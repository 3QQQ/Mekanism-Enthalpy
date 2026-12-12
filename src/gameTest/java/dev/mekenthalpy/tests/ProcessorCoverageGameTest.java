package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProcessorCoverageGameTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    static final List<String> THERMAL_PROCESSORS = List.of("bottler", "brewer", "centrifuge", "chiller", "crafter",
            "crucible", "crystallizer", "furnace", "insolator", "press", "pulverizer", "pyrolyzer", "refinery", "sawmill", "smelter");

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void originalThermalProcessorsAcceptNativeMekSpeed(GameTestHelper test) {
        for (String name : THERMAL_PROCESSORS) {
            var tile = CrossSmelterGameTest.place(test, MACHINE, new ResourceLocation("thermal", "machine_" + name));
            var parts = MachineParts.get(tile);
            var upgrade = new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8);
            test.assertTrue(tile instanceof MachineBlockEntity && parts != null && parts.install(0, upgrade)
                            && upgrade.isEmpty() && parts.speedMultiplier() > 1,
                    "The official processing machine accepts all eight native speed upgrades " + name);
        }
        System.out.println("MKE_PHASE7_THERMAL_COVERAGE machines=" + THERMAL_PROCESSORS.size());
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void mekProcessorFamiliesAndFactoriesUseTheOfficialThermalStorageParts(GameTestHelper test) {
        var processors = List.of("energized_smelter", "enrichment_chamber", "crusher", "osmium_compressor", "combiner",
                "purification_chamber", "chemical_injection_chamber", "metallurgic_infuser", "precision_sawmill");
        for (String id : processors) {
            verify(test, new ResourceLocation("mekanism", id));
        }
        int factories = 0;
        for (FactoryTier tier : FactoryTier.values()) {
            for (FactoryType type : FactoryType.values()) {
                verify(test, ForgeRegistries.BLOCKS.getKey(MekanismBlocks.getFactory(tier, type).getBlock()));
                factories++;
            }
        }
        System.out.println("MKE_PHASE7_MEK_COVERAGE machines=" + processors.size() + " factories=" + factories);
        test.succeed();
    }

    private static void verify(GameTestHelper test, ResourceLocation id) {
        var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, MACHINE, id);
        var energy = CrossSmelterGameTest.mekEnergy(tile);
        var nativeCapacity = energy.getMaxEnergy().copy();
        var nativeDebit = energy.getEnergyPerTick().copy();
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                        && parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL))
                        && energy.getMaxEnergy().equals(nativeCapacity.multiply(12))
                        && energy.getEnergyPerTick().equals(nativeDebit.multiply(2)),
                "The hardened component doubles power and the storage coil expands only the buffer on " + id);
    }
}
