package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.registries.MekanismGases;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekAddonComponentHostGameTest {
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void mekAddonComponentsUseTheirOwnNativeContainers(GameTestHelper test) {
        verifyEnergy(test, "evolvedmekanism", List.of("overclocked_smelting_factory", "overclocked_energy_cube", "overclocked_lunar_generator"));
        verifyEnergy(test, "mekanism_extras", List.of("absolute_smelting_factory", "absolute_energy_cube"));
        verifyEnergy(test, "mekmm", List.of("cnc_rolling_mill", "ultimate_rolling_mill_factory", "large_gas_burning_generator",
                "replicator", "fluid_replicator"));
        for (String mod : List.of("evolvedmekanism", "mekanism_extras")) {
            if (!ModList.get().isLoaded(mod)) {
                continue;
            }
            String tier = mod.equals("evolvedmekanism") ? "overclocked_" : "absolute_";
            var fluid = place(test, mod, tier + "fluid_tank");
            var tank = fluid.getFluidTanks(null).get(0);
            int capacity = tank.getCapacity();
            test.assertTrue(MachineParts.get(fluid).install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                            && tank.getCapacity() == capacity * 2, "Double the actual add-on fluid tank: " + mod);
            var chemical = place(test, mod, tier + "chemical_tank");
            var gas = chemical.getGasTanks(null).get(0);
            long gasCapacity = gas.getCapacity();
            test.assertTrue(MachineParts.get(chemical).install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                            && gas.getCapacity() == gasCapacity * 2, "Double the actual add-on chemical tank: " + mod);
            var bin = place(test, mod, tier + "bin");
            var slot = bin.getInventorySlots(null).get(0);
            var example = new ItemStack(Items.STONE);
            int count = slot.getLimit(example);
            test.assertTrue(MachineParts.get(bin).install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                            && slot.getLimit(example) == count * 2, "Double the actual add-on bin: " + mod);
            System.out.println("MKE_FORGE_ADDON_STORAGE_OK " + mod);
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void extrasTierInstallerKeepsEnergyAndParts(GameTestHelper test) {
        String extras = "mekanism_extras";
        if (ModList.get().isLoaded(extras)) {
            verifyEnergyUpgrade(test, extras, "absolute_energy_cube", "supreme_tier_installer", "supreme_energy_cube");
            verifyEnergyUpgrade(test, extras, "absolute_smelting_factory", "supreme_tier_installer", "supreme_smelting_factory");
            System.out.println("MKE_FORGE_EXTRAS_INSTALLER_ENERGY_OK");
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void extrasTierInstallerKeepsStoredResourcesAndParts(GameTestHelper test) {
        String extras = "mekanism_extras";
        if (ModList.get().isLoaded(extras)) {
            var fluid = place(test, extras, "absolute_fluid_tank");
            var water = fluid.getFluidTanks(null).get(0);
            int fluidAmount = water.getCapacity() + 1;
            var saved = installParts(test, fluid, false).serializeNBT();
            water.setStackUnchecked(new FluidStack(Fluids.WATER, fluidAmount));
            var upgradedFluid = upgrade(test, fluid, extras, "supreme_tier_installer", "supreme_fluid_tank");
            var restoredWater = upgradedFluid.getFluidTanks(null).get(0).getFluid();
            test.assertTrue(restoredWater.getFluid() == Fluids.WATER && restoredWater.getAmount() == fluidAmount
                            && MachineParts.get(upgradedFluid).serializeNBT().equals(saved),
                    "Keep the larger fluid stock and component in the Extras fluid tank");

            var chemical = place(test, extras, "absolute_chemical_tank");
            var gas = chemical.getGasTanks(null).get(0);
            long gasAmount = gas.getCapacity() + 1;
            installParts(test, chemical, false);
            gas.setStackUnchecked(MekanismGases.HYDROGEN.getStack(gasAmount));
            var upgradedChemical = upgrade(test, chemical, extras, "supreme_tier_installer", "supreme_chemical_tank");
            var restoredGas = upgradedChemical.getGasTanks(null).get(0);
            test.assertTrue(restoredGas.getType() == MekanismGases.HYDROGEN.getChemical() && restoredGas.getStored() == gasAmount
                            && MachineParts.get(upgradedChemical).serializeNBT().equals(saved),
                    "Keep the larger chemical stock and component in the Extras chemical tank");
            verifyBinUpgrade(test, extras, "absolute_bin", "supreme_tier_installer", "supreme_bin");
            System.out.println("MKE_FORGE_EXTRAS_INSTALLER_STORAGE_OK");
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void evolvedTierInstallersKeepContentsAndParts(GameTestHelper test) {
        String evolved = "evolvedmekanism";
        if (ModList.get().isLoaded(evolved)) {
            verifyBinUpgrade(test, evolved, "overclocked_bin", "max_tier_installer", "multiversal_bin");
            verifyBinUpgrade(test, evolved, "overclocked_bin", "quantum_tier_installer", "quantum_bin");
            verifyEnergyUpgrade(test, evolved, "overclocked_energy_cube", "max_tier_installer", "multiversal_energy_cube");
            System.out.println("MKE_FORGE_EVOLVED_INSTALLERS_OK");
        }
        test.succeed();
    }

    private static void verifyEnergyUpgrade(GameTestHelper test, String mod, String source, String installer, String target) {
        var tile = place(test, mod, source);
        var energy = tile.getEnergyContainers(null).get(0);
        var before = energy.getMaxEnergy().multiply(7);
        var saved = installParts(test, tile, true).serializeNBT();
        energy.setEnergy(before);
        test.assertTrue(energy.getEnergy().equals(before), "Seed a charge that requires the source components");
        var upgraded = upgrade(test, tile, mod, installer, target);
        test.assertTrue(upgraded.getEnergyContainers(null).get(0).getEnergy().equals(before)
                        && MachineParts.get(upgraded).serializeNBT().equals(saved),
                "Keep all energy and both components after upgrading " + source);
        var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, upgraded);
        test.assertTrue(restored.getEnergyContainers(null).get(0).getEnergy().equals(before)
                        && MachineParts.get(restored).serializeNBT().equals(saved),
                "Read the upgraded " + target + " and its parts from the region");
    }

    private static void verifyBinUpgrade(GameTestHelper test, String mod, String source, String installer, String target) {
        var bin = place(test, mod, source);
        var slot = bin.getInventorySlots(null).get(0);
        int count = slot.getLimit(new ItemStack(Items.STONE)) + 1;
        var saved = installParts(test, bin, false).serializeNBT();
        test.assertTrue(slot.insertItem(new ItemStack(Items.STONE, count), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                "Seed a bin count that requires the source component");
        var upgraded = upgrade(test, bin, mod, installer, target);
        var restored = upgraded.getInventorySlots(null).get(0);
        test.assertTrue(restored.getStack().is(Items.STONE) && restored.getCount() == count, "Keep the entire bin stock after " + installer);
        test.assertTrue(MachineParts.get(upgraded).serializeNBT().equals(saved), "Keep the bin component after " + installer);
    }

    private static MachineParts installParts(GameTestHelper test, TileEntityMekanism tile, boolean coil) {
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                        && (!coil || parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL))),
                "Install Thermal parts on " + tile.getBlockState());
        return parts;
    }

    static TileEntityMekanism upgrade(GameTestHelper test, TileEntityMekanism tile, String mod, String installer, String target) {
        return upgrade(test, tile, ResourceLocation.fromNamespaceAndPath(mod, installer), ResourceLocation.fromNamespaceAndPath(mod, target));
    }

    static TileEntityMekanism upgrade(GameTestHelper test, TileEntityMekanism tile, ResourceLocation installer, ResourceLocation target) {
        var player = RedstoneFactoryGameTest.nearby(test);
        var stack = CrossSmelterGameTest.part(installer);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var pos = tile.getBlockPos();
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        test.assertTrue(stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(),
                "Run the actual tier installer " + installer + " for " + target);
        test.assertTrue(stack.isEmpty(), "Consume one tier installer");
        var upgraded = test.getLevel().getBlockEntity(pos);
        test.assertTrue(upgraded instanceof TileEntityMekanism
                        && target.equals(ForgeRegistries.BLOCKS.getKey(upgraded.getBlockState().getBlock())),
                "Upgrade the block to " + target);
        return (TileEntityMekanism) upgraded;
    }

    private static void verifyEnergy(GameTestHelper test, String mod, List<String> devices) {
        if (!ModList.get().isLoaded(mod)) {
            return;
        }
        for (String device : devices) {
            var tile = place(test, mod, device);
            var energy = tile.getEnergyContainers(null).get(0);
            var original = energy.getMaxEnergy().copy();
            var parts = MachineParts.get(tile);
            test.assertTrue(parts != null && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                            && parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL))
                            && energy.getMaxEnergy().equals(original.multiply(12)), "Expand the native add-on buffer: " + mod + ":" + device);
            System.out.println("MKE_FORGE_ADDON_ENERGY_OK " + mod + ":" + device);
        }
    }

    private static TileEntityMekanism place(GameTestHelper test, String mod, String device) {
        return (TileEntityMekanism) CrossSmelterGameTest.place(test, new BlockPos(0, 1, 0), ResourceLocation.fromNamespaceAndPath(mod, device));
    }
}

