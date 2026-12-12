package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekanism.common.capabilities.heat.BasicHeatCapacitor;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityResistiveHeater;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class NativeGeneratorEfficiencyTest {
    private static final BlockPos SOURCE = new BlockPos(1, 1, 5);

    @GameTest(template = "power", batch = "nativeEtheneEfficiency")
    public static void etheneYieldChangesWhileHydrogenKeepsItsNativeBudget(GameTestHelper test) {
        var part = EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT;
        if (!AddonPowerTest.checkGeneratorRecipe(test, part.toStack())) {
            test.succeed();
            return;
        }
        var gas = AddonPowerTest.place(test, SOURCE, "mekanismgenerators:gas_burning_generator");
        var tank = gas.getChemicalTanks(null).getFirst();
        var buffer = MekanismMachineSupport.energy(gas);
        long fuelCapacity = tank.getCapacity();
        var ethene = MekanismChemicals.ETHENE.asStack(1).getData(IMekanismDataMapTypes.INSTANCE.chemicalFuel());
        long plainPerMillibucket = ethene.energyPerTick() * ethene.burnTicks();
        long boostedPerTick = ethene.energyPerTick() + ethene.energyPerTick() / 4;
        long boostedPerMillibucket = boostedPerTick * ethene.burnTicks();
        tank.setStack(MekanismChemicals.ETHENE.asStack(fuelCapacity));
        buffer.setEnergy(buffer.getMaxEnergy() - plainPerMillibucket);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(tank.getStored() == fuelCapacity - 1 && buffer.getEnergy() == buffer.getMaxEnergy(),
                "The unmodified machine must settle a complete millibucket");

        AddonPowerTest.component(test, gas, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, gas, 0, part.toStack());
        test.assertTrue(MachineUpgrades.installAugment(gas, 1, part.toStack()) == MachineUpgrades.InstallResult.INSTALL_LIMIT,
                "One efficiency augment fits each generator");
        AddonPowerTest.augment(test, gas, 1, EnthalpyItems.GAS_BURN_RATE_AUGMENT.toStack());
        long capacity = buffer.getMaxEnergy();

        buffer.setEnergy(capacity - boostedPerTick + 1);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(tank.getStored() == fuelCapacity - 1 && buffer.getEnergy() == capacity - boostedPerTick + 1,
                "An almost-full buffer cannot spend fuel for an unaffordable burn tick");
        buffer.setEnergy(capacity - boostedPerMillibucket);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(tank.getStored() == fuelCapacity - 2 && buffer.getEnergy() == capacity
                        && ((NativeGenerator.Gas) gas).mekenthalpy$lastEfficientGasProduction() == boostedPerMillibucket,
                "One boosted millibucket fills exactly its budget, even with the burn-rate augment");
        AddonPowerTest.tick(test, gas);
        test.assertTrue(tank.getStored() == fuelCapacity - 2 && buffer.getEnergy() == capacity,
                "Full storage does not burn ethene");

        var restored = AddonPowerTest.reloadGenerator(test, gas);
        tank = restored.getChemicalTanks(null).getFirst();
        buffer = MekanismMachineSupport.energy(restored);
        test.assertTrue(MachineUpgrades.augment(restored, 0).is(part.get())
                        && tank.getStored() == fuelCapacity - 2 && buffer.getEnergy() == capacity,
                "Loading preserves the efficiency augment, ethene and stored FE");
        buffer.setEnergy(capacity - boostedPerMillibucket);
        AddonPowerTest.tick(test, restored);
        test.assertTrue(tank.getStored() == fuelCapacity - 3 && buffer.getEnergy() == capacity, "Loaded equipment retains the full ethene bonus");

        tank.setStack(MekanismChemicals.ETHENE.asStack(0));
        AddonPowerTest.tick(test, restored);
        long hydrogenLoad = fuelCapacity / 2;
        tank.setStack(MekanismChemicals.HYDROGEN.asStack(hydrogenLoad));
        buffer.setEnergy(0);
        AddonPowerTest.tick(test, restored);
        long hydrogenUsed = hydrogenLoad - tank.getStored();
        long hydrogenFE = buffer.getEnergy();
        test.assertTrue(hydrogenUsed > 0 && ((NativeGenerator.Gas) restored).mekenthalpy$lastEfficientGasProduction() < 0,
                "The same augment never selects hydrogen for increased yield");
        test.assertTrue(MachineUpgrades.removeAugment(restored, 0).is(part.get()), "The efficiency augment can be removed normally");
        tank.setStack(MekanismChemicals.HYDROGEN.asStack(hydrogenLoad));
        buffer.setEnergy(0);
        AddonPowerTest.tick(test, restored);
        test.assertTrue(hydrogenLoad - tank.getStored() == hydrogenUsed && buffer.getEnergy() == hydrogenFE,
                "Hydrogen has the same fuel debit and FE with or without the efficiency augment");
        LogUtils.getLogger().info("MKE_ETHENE_EFFICIENCY_OK ethene_plain_per_mb={} ethene_boosted_per_mb={} hydrogen={}mB:{}FE",
                plainPerMillibucket, boostedPerMillibucket, hydrogenUsed, hydrogenFE);
        test.succeed();
    }

    @GameTest(template = "power", batch = "nativeLavaHeatEfficiency")
    public static void activeAndPassiveLavaUseTheSameHeatAndFuelBudget(GameTestHelper test) {
        if (!AddonPowerTest.checkGeneratorRecipe(test, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack())) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        for (boolean passive : new boolean[]{false, true}) {
            var generator = heatGenerator(test);
            var side = generator.getBlockPos().west();
            var tank = generator.getFluidTanks(null).getFirst();
            if (passive) {
                level.setBlockAndUpdate(side, Blocks.LAVA.defaultBlockState());
            } else {
                tank.setStack(new FluidStack(Fluids.LAVA, 2_000));
            }
            for (int i = 0; i < 120; i++) {
                AddonPowerTest.tick(test, generator);
            }
            compareHeatTick(test, generator, passive ? "adjacent_lava" : "lava_tank");
            if (passive) {
                test.assertTrue(level.getFluidState(side).isSource(), "Passive generation must leave the nearby lava source intact");
                level.setBlockAndUpdate(side, Blocks.AIR.defaultBlockState());
            } else {
                var restored = AddonPowerTest.reloadGenerator(test, generator);
                var energy = MekanismMachineSupport.energy(restored);
                tank = restored.getFluidTanks(null).getFirst();
                int remaining = tank.getFluidAmount();
                test.assertTrue(MachineUpgrades.augment(restored, 0).is(EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.get()),
                        "The heat generator retains the part when loaded");
                energy.setEnergy(energy.getMaxEnergy());
                AddonPowerTest.tick(test, restored);
                test.assertTrue(tank.getFluidAmount() == remaining && energy.getEnergy() == energy.getMaxEnergy(),
                        "A full buffer does not consume more tank lava");
            }
        }
        test.succeed();
    }

    @GameTest(template = "power", batch = "nativeExternalHeatEfficiency")
    public static void resistiveHeatCannotYieldMoreEnergyThanTheHeaterPaid(GameTestHelper test) {
        if (!AddonPowerTest.checkGeneratorRecipe(test, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack())) {
            test.succeed();
            return;
        }
        var heater = (TileEntityResistiveHeater) AddonPowerTest.place(test, SOURCE.below(), "mekanism:resistive_heater");
        heater.setEnergyUsageFromPacket(1_000);
        var feeder = heater.getEnergyContainer();
        var generator = heatGenerator(test);
        var output = MekanismMachineSupport.energy(generator);
        long totalDebited = 0;
        for (int tick = 0; tick < 80; tick++) {
            feeder.setEnergy(1_000);
            AddonPowerTest.tick(test, heater);
            AddonPowerTest.tick(test, generator);
            totalDebited += 1_000 - feeder.getEnergy();
        }
        compareHeatTick(test, generator, "resistive_heater");
        output.setEnergy(0);
        long boostedInput = 0;
        for (int tick = 0; tick < 100; tick++) {
            feeder.setEnergy(1_000);
            AddonPowerTest.tick(test, heater);
            AddonPowerTest.tick(test, generator);
            boostedInput += 1_000 - feeder.getEnergy();
        }
        long boostedOutput = output.getEnergy();
        test.assertTrue(boostedOutput > 0 && boostedOutput < boostedInput && totalDebited > 0,
                "The augmented heat generator cannot make a net gain from electrically supplied heat");
        LogUtils.getLogger().info("MKE_HEAT_FEEDBACK_OK resistive_input={} recovered_FE={}", boostedInput, boostedOutput);
        test.succeed();
    }

    private static TileEntityMekanism heatGenerator(GameTestHelper test) {
        return AddonPowerTest.place(test, SOURCE, "mekanismgenerators:heat_generator");
    }

    static void compareHeatTick(GameTestHelper test, TileEntityMekanism generator, String source) {
        var heat = (BasicHeatCapacitor) generator.getHeatCapacitors(null).getFirst();
        var tank = generator.getFluidTanks(null).getFirst();
        var energy = MekanismMachineSupport.energy(generator);
        double initialHeat = heat.getHeat();
        var initialFuel = tank.getFluid().copy();
        energy.setEnergy(0);
        AddonPowerTest.tick(test, generator);
        double settledHeat = heat.getHeat();
        int settledFuel = tank.getFluidAmount();
        long nativeYield = energy.getEnergy();
        test.assertTrue(nativeYield >= 4, "The fixture must generate measurable energy before testing " + source);

        AddonPowerTest.component(test, generator, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, generator, 0, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
        heat.setHeat(initialHeat);
        tank.setStack(initialFuel);
        energy.setEnergy(0);
        AddonPowerTest.tick(test, generator);
        long boostedYield = energy.getEnergy();
        test.assertTrue(boostedYield > nativeYield && boostedYield <= nativeYield + nativeYield / 4
                        && tank.getFluidAmount() == settledFuel && Math.abs(heat.getHeat() - settledHeat) < 0.000001,
                "The same lava and heat settlement must credit more FE for " + source);
        LogUtils.getLogger().info("MKE_HEAT_EFFICIENCY_OK {} fuel={}mB plain={} boosted={}",
                source, initialFuel.getAmount() - settledFuel, nativeYield, boostedYield);
    }
}
