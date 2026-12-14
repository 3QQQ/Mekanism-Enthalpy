package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.attachments.containers.energy.AttachedEnergy;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.capabilities.heat.BasicHeatCapacitor;
import mekanism.common.config.value.CachedIntValue;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class ExtendedGeneratorTest {
    private static final BlockPos SOURCE = new BlockPos(2, 1, 8);
    private static final String WIND = "mekanismgenerators:wind_generator";
    private static final String GIZMO_HEAT = "mekanismgizmo:heat_fusion";
    private static final String COMPRESSED_WIND = "compactmekanismmachines:compressed_wind_generator_x2";

    @GameTest(template = "power", batch = "gizmoHeat")
    public static void fusedHeatUsesNativeHeatAndLavaPorts(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekanismgizmo")) {
            test.succeed();
            return;
        }
        var tile = AddonPowerTest.place(test, SOURCE, GIZMO_HEAT);
        var heater = item("mekanismgenerators:heat_generator", 2);
        tile.getInventorySlots(null).getFirst().setStack(heater);
        var heat = (BasicHeatCapacitor) tile.getHeatCapacitors(null).getFirst();
        heat.setHeat(heat.getHeatCapacity() * 620);
        tile.getFluidTanks(null).getFirst().setStack(new FluidStack(Fluids.LAVA, 18_000));
        NativeGeneratorEfficiencyTest.compareHeatTick(test, tile, "gizmo_heat_fusion");
        verifyFluidReadback(test, GIZMO_HEAT, Fluids.LAVA, AutomationType.EXTERNAL);
        test.succeed();
    }

    @GameTest(template = "power", batch = "compressedWindCrafting")
    public static void nativeWindCompressionKeepsChargePartsAndBattery(GameTestHelper test) {
        if (!ModList.get().isLoaded("compactmekanismmachines")) {
            test.succeed();
            return;
        }
        var donor = AddonPowerTest.place(test, SOURCE, WIND);
        AddonPowerTest.component(test, donor, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, donor, 0, EnthalpyItems.RENEWABLE_GENERATION_AUGMENT.toStack());
        MekanismMachineSupport.energy(donor).setEnergy(12_345);
        donor.getInventorySlots(null).getFirst().setStack(MekanismItems.ENERGY_TABLET.get().getDefaultInstance());
        var carried = item(WIND, 1);
        carried.applyComponents(donor.collectComponents());
        MekanismMachineSupport.saveToDrop(donor, carried);
        var other = item(WIND, 1);
        other.set(MekanismDataComponents.ATTACHED_ENERGY, new AttachedEnergy(List.of(6_789L)));
        var circuit = item("mekanism:basic_control_circuit", 1);
        var level = test.getLevel();
        var recipe = (CraftingRecipe) level.getRecipeManager().byKey(ResourceLocation.parse(COMPRESSED_WIND)).orElseThrow().value();
        var input = CraftingInput.of(3, 1, List.of(carried, circuit, other));
        test.assertTrue(recipe.matches(input, level), "Use the original compressed wind recipe");
        var product = recipe.assemble(input, level.registryAccess());
        test.assertTrue(product.is(item(COMPRESSED_WIND, 1).getItem()) && MachineUpgrades.hasCarriedParts(product)
                        && product.get(MekanismDataComponents.ATTACHED_ENERGY).containers().equals(List.of(19_134L))
                        && product.get(MekanismDataComponents.ATTACHED_ITEMS).containers().getFirst().is(MekanismItems.ENERGY_TABLET.get()),
                "Merge exact FE totals and preserve original parts and one charging item");
        var compressed = AddonPowerTest.place(test, SOURCE, COMPRESSED_WIND);
        compressed.applyComponentsFromItemStack(product);
        test.assertTrue(MekanismMachineSupport.energy(compressed).getEnergy() == 19_134
                        && MachineUpgrades.augment(compressed, 0).is(EnthalpyItems.RENEWABLE_GENERATION_AUGMENT.get()),
                "Place the crafted generator with the transferred charge and production augment");
        var conflict = CraftingInput.of(3, 1, List.of(carried, circuit, carried.copy()));
        test.assertTrue(recipe.assemble(conflict, level.registryAccess()).isEmpty(), "Keep the donors when their installed parts conflict");
        LogUtils.getLogger().info("MKE_COMPRESSED_WIND_CRAFT_OK 12345+6789 FE and 1 battery");
        test.succeed();
    }

    @GameTest(template = "power", batch = "compactGeneratorBuffers")
    public static void compactGeneratorsKeepTheirFuelAndCoolingPlans(GameTestHelper test) throws ReflectiveOperationException {
        if (ModList.get().isLoaded("compactmekanismmachines")) {
            verifyCompactFission(test);
        }
        for (var machine : CompactGenerator.values()) {
            if (ModList.get().isLoaded(machine.mod)) {
                var original = runCompactCycle(test, machine, false, false);
                var fitted = runCompactCycle(test, machine, true, false);
                test.assertTrue(original.generated > 0 && original.fuelUsed > 0 && original.equals(fitted),
                        "An expanded buffer leaves the native fuel and power settlement intact on " + machine.id
                                + " " + original + " -> " + fitted);
                if (machine == CompactGenerator.TURBINE) {
                    verifyTurbineCapacity(test, machine.id);
                } else {
                    verifyFluidReadback(test, machine.id, Fluids.WATER, AutomationType.EXTERNAL);
                    verifySteamReadback(test, machine);
                }
                if (machine == CompactGenerator.FUSION) {
                    var efficient = runCompactCycle(test, machine, true, true);
                    test.assertTrue(efficient.generated == fitted.generated + fitted.generated / 4
                                    && efficient.fuelUsed == fitted.fuelUsed && efficient.waterUsed == fitted.waterUsed && efficient.steamMade == fitted.steamMade,
                            "Compact fusion efficiency recovers more native casing heat with the same fuel and water " + efficient);
                    LogUtils.getLogger().info("MKE_COMPACT_FUSION_HEAT {} -> {} FE", fitted.generated, efficient.generated);
                }
                LogUtils.getLogger().info("MKE_COMPACT_GENERATOR_OK {} {}", machine.id, fitted);
            }
        }
        test.succeed();
    }

    @GameTest(template = "power", batch = "compactTurbineConversion")
    public static void compactTurbineCreditsTheActualSteamConversion(GameTestHelper test) {
        var machine = CompactGenerator.TURBINE;
        if (!ModList.get().isLoaded(machine.mod)) {
            test.succeed();
            return;
        }
        var baseline = runCompactCycle(test, machine, true, false);
        var tile = AddonPowerTest.place(test, SOURCE, machine.id);
        AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        double nativeMaximum = ((NativeGenerator.SteamTurbine) tile).getMaxProduction();
        test.assertTrue(new MachineUpgrades.AugmentCatalogue(tile).entries().stream().anyMatch(entry ->
                entry.item().equals(EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.getId())),
                "Offer steam conversion even at the native condensate capacity limit");
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
        tile = AddonPowerTest.reloadGenerator(test, tile);
        var turbine = (NativeGenerator.SteamTurbine) tile;
        var buffer = MekanismMachineSupport.energy(tile);
        var steam = tile.getChemicalTanks(null).getFirst();
        var water = tile.getFluidTanks(null).getFirst();
        var fuel = MekanismChemicals.STEAM.asStack(machine.fuelAmount);
        steam.setStack(fuel.copy());
        AddonPowerTest.tick(test, tile);
        long actual = buffer.getEnergy();
        test.assertTrue(baseline.generated > 0 && actual == baseline.generated + baseline.generated / 4
                && turbine.getProductionRate() == actual && turbine.getMaxProduction() == nativeMaximum * 1.25
                && machine.fuelAmount - steam.getStored() == baseline.fuelUsed && water.getFluidAmount() == -baseline.waterUsed,
                "Meter the actual yield exactly once, preserving the steam and condensate transactions " + baseline + " -> " + actual);
        for (long room : new long[]{0, 1}) {
            buffer.setEnergy(buffer.getMaxEnergy() - room);
            AddonPowerTest.tick(test, tile);
            test.assertTrue(turbine.getProductionRate() == 0 && buffer.getNeeded() == room
                    && machine.fuelAmount - steam.getStored() == baseline.fuelUsed && water.getFluidAmount() == -baseline.waterUsed,
                    "Pause without steam loss when the buffer cannot receive one unit of steam");
        }
        MachineUpgrades.removeAugment(tile, 0);
        buffer.setEnergy(0);
        steam.setStack(fuel);
        AddonPowerTest.tick(test, tile);
        test.assertTrue(buffer.getEnergy() == baseline.generated && turbine.getProductionRate() == baseline.generated
                && turbine.getMaxProduction() == nativeMaximum, "Uninstall returns both meters to the original conversion");
        steam.setEmpty();
        AddonPowerTest.tick(test, tile);
        test.assertTrue(turbine.getProductionRate() == 0, "An empty steam inlet must not show a stale value");
        LogUtils.getLogger().info("MKE_COMPACT_STEAM_OK {} -> {} MEK units, {} steam, {} water, reload, full and uninstall",
                baseline.generated, actual, baseline.fuelUsed, -baseline.waterUsed);
        test.succeed();
    }

    private static void verifyTurbineCapacity(GameTestHelper test, String id) throws ReflectiveOperationException {
        var capacity = compactIntConfig("turbineFluidCapacity");
        int original = capacity.get();
        try {
            capacity.set(Integer.MAX_VALUE);
            var tile = AddonPowerTest.place(test, SOURCE, id);
            AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            test.assertTrue(MachineUpgrades.installAugment(tile, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.WRONG_MACHINE,
                    "The condensate tank at the native maximum has no meaningful capacity boost");
            capacity.set(1_000_000);
            verifyFluidReadback(test, id, Fluids.WATER, AutomationType.INTERNAL);
        } finally {
            capacity.set(original);
        }
    }

    private static CachedIntValue compactIntConfig(String field) throws ReflectiveOperationException {
        var config = Class.forName("com.CompactMekanismMachines.common.config.CompactMekanismMachinesConfig");
        var storage = config.getField("storage").get(null);
        return (CachedIntValue) storage.getClass().getField(field).get(storage);
    }

    private static void verifyCompactFission(GameTestHelper test) throws ReflectiveOperationException {
        String id = "compactmekanismmachines:compact_fission_reactor";
        var capacity = compactIntConfig("cfrCoolantFluidTankCapacity");
        int original = capacity.get();
        try {
            capacity.set(Integer.MAX_VALUE);
            var fullSize = AddonPowerTest.place(test, SOURCE, id);
            AddonPowerTest.component(test, fullSize, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            test.assertTrue(MachineUpgrades.installAugment(fullSize, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack())
                            == MachineUpgrades.InstallResult.WRONG_MACHINE,
                    "A compact fission water tank at the integer limit does not offer fluid expansion");

            capacity.set(1_000_000);
            var tile = AddonPowerTest.place(test, SOURCE, id);
            var water = tile.getFluidTanks(null).getFirst();
            var fuel = tile.getChemicalTanks(null).get(0);
            var sodium = tile.getChemicalTanks(null).get(1);
            var heated = tile.getChemicalTanks(null).get(2);
            var waste = tile.getChemicalTanks(null).get(3);
            long nativeSodium = sodium.getCapacity();
            long nativeHeated = heated.getCapacity();
            long nativeFuel = fuel.getCapacity();
            long nativeWaste = waste.getCapacity();
            AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            AddonPowerTest.augment(test, tile, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
            AddonPowerTest.augment(test, tile, 1, EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.toStack());
            var stats = MachineUpgrades.stats(tile);
            int expandedWater = stats.processingFluidCapacity(1_000_000);
            test.assertTrue(expandedWater > 1_000_000 && water.getCapacity() == expandedWater
                            && sodium.getCapacity() == stats.processingChemicalCapacity(nativeSodium) && sodium.getCapacity() > nativeSodium
                            && heated.getCapacity() == stats.processingChemicalCapacity(nativeHeated) && heated.getCapacity() > nativeHeated
                            && fuel.getCapacity() == nativeFuel && waste.getCapacity() == nativeWaste
                            && MachineAugmentPreview.capture(tile).mode() == MachineAugmentPreview.Mode.REACTOR_COOLANT,
                    "Fit only the physical coolant buffers of a compact fission reactor");
            water.insert(new FluidStack(Fluids.WATER, expandedWater), Action.EXECUTE, AutomationType.EXTERNAL);
            fuel.setStack(MekanismChemicals.FISSILE_FUEL.asStack(1));
            AddonPowerTest.tick(test, tile);
            int waterUsed = expandedWater - water.getFluidAmount();
            test.assertTrue(waterUsed > 0 && heated.getStored() == waterUsed && heated.getStack().is(MekanismChemicals.STEAM)
                            && fuel.isEmpty() && waste.getStored() == 1,
                    "Compact fission converts the measured water to steam and accounts for fuel and waste");
            water.setEmpty();
            heated.setEmpty();
            long sodiumIn = sodium.getCapacity();
            test.assertTrue(sodium.insert(MekanismChemicals.SODIUM.asStack(sodiumIn), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(),
                    "Fill the expanded native sodium tank");
            fuel.setStack(MekanismChemicals.FISSILE_FUEL.asStack(1));
            AddonPowerTest.tick(test, tile);
            long sodiumUsed = sodiumIn - sodium.getStored();
            test.assertTrue(sodiumUsed > 0 && heated.getStored() == sodiumUsed && heated.getStack().is(MekanismChemicals.SUPERHEATED_SODIUM)
                            && fuel.isEmpty() && waste.getStored() == 2,
                    "Compact fission converts the measured sodium to heated coolant");
            var restored = AddonPowerTest.reloadGenerator(test, tile);
            test.assertTrue(MachineUpgrades.augment(restored, 1).is(EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.get())
                            && restored.getChemicalTanks(null).get(1).getStored() == sodiumIn - sodiumUsed
                            && restored.getChemicalTanks(null).get(2).getStored() == sodiumUsed,
                    "Read the original cold and heated coolant accounts from the compact reactor save");
            test.assertTrue(MachineUpgrades.removeAugment(restored, 1).is(EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.get()),
                    "Remove the compact reactor's installed augment");
            restored = AddonPowerTest.reloadGenerator(test, restored);
            var restoredSodium = restored.getChemicalTanks(null).get(1);
            long componentOnly = MachineUpgrades.stats(restored).processingChemicalCapacity(nativeSodium);
            test.assertTrue(restoredSodium.getStored() == sodiumIn - sodiumUsed && restoredSodium.getStored() > componentOnly
                            && restoredSodium.getCapacity() == componentOnly
                            && restoredSodium.insert(MekanismChemicals.SODIUM.asStack(1), Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1,
                    "Retain over-capacity coolant on downgrade and block further insertion");
            LogUtils.getLogger().info("MKE_COMPACT_FISSION_COOLANT_OK water={} mB sodium={} mB", waterUsed, sodiumUsed);
        } finally {
            capacity.set(original);
        }
    }

    private static void verifySteamReadback(GameTestHelper test, CompactGenerator machine) {
        var tile = AddonPowerTest.place(test, SOURCE, machine.id);
        var chemical = steamFor(machine);
        var steam = steamOutput(tile, chemical);
        long nativeCapacity = steam.getCapacity();
        AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.toStack());
        long expanded = nativeCapacity + nativeCapacity / 2;
        test.assertTrue(expanded > nativeCapacity && steam.getCapacity() == expanded
                        && steam.insert(chemical, Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1
                        && steam.insert(chemical.copyWithAmount(expanded), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                "Keep the native steam output rules with the expanded tank " + machine.id);
        var restored = AddonPowerTest.reloadGenerator(test, tile);
        test.assertTrue(MachineUpgrades.augment(restored, 0).is(EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.get())
                        && steamOutput(restored, chemical).getStored() == expanded,
                "Read back the expanded steam account " + machine.id);
        MachineUpgrades.removeAugment(restored, 0);
        var restoredSteam = steamOutput(AddonPowerTest.reloadGenerator(test, restored), chemical);
        test.assertTrue(restoredSteam.getCapacity() == nativeCapacity && restoredSteam.getStored() == expanded
                        && restoredSteam.extract(13, Action.EXECUTE, AutomationType.EXTERNAL).getAmount() == 13,
                "Retain and drain stored steam after uninstalling the augment " + machine.id);
    }

    private static ChemicalStack steamFor(CompactGenerator machine) {
        return machine == CompactGenerator.NAQUADAH
                ? new ChemicalStack(MekanismAPI.CHEMICAL_REGISTRY.getHolder(ResourceLocation.parse("mekanism_extras:polonium_containing_steam")).orElseThrow(), 1)
                : MekanismChemicals.STEAM.asStack(1);
    }

    private static IChemicalTank steamOutput(TileEntityMekanism tile, ChemicalStack steam) {
        return tile.getChemicalTanks(null).stream().filter(tank -> tank.isValid(steam)).findFirst().orElseThrow();
    }

    private static Cycle runCompactCycle(GameTestHelper test, CompactGenerator machine, boolean fitted, boolean efficiency) {
        var tile = AddonPowerTest.place(test, SOURCE, machine.id);
        var level = test.getLevel();
        if (machine != CompactGenerator.TURBINE) {
            if (machine == CompactGenerator.FUSION) {
                var casing = (BasicHeatCapacitor) tile.getHeatCapacitors(null).getFirst();
                casing.setHeat(casing.getHeatCapacity() * 100_000);
            }
            var tag = tile.saveWithFullMetadata(level.registryAccess());
            // Restore an already ignited fixture through the addon's ordinary saved fields.
            tag.putBoolean("burning", true);
            tag.putDouble(machine.temperatureTag, 500_000_000);
            tag.putDouble("last_plasma_temperature", 500_000_000);
            tag.putInt("injection_rate", 4);
            tile = (TileEntityMekanism) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), tag, level.registryAccess());
            level.setBlockEntity(tile);
        }
        var energy = MekanismMachineSupport.energy(tile);
        long nativeCapacity = energy.getMaxEnergy();
        if (fitted) {
            AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            test.assertTrue(energy.getMaxEnergy() == nativeCapacity * 2 && energy.insert(1, Action.SIMULATE, AutomationType.EXTERNAL) == 1
                            && MachineAugmentPreview.capture(tile).mode() == MachineAugmentPreview.Mode.GENERATOR_STORAGE
                            && new MachineUpgrades.AugmentCatalogue(tile).entries().stream()
                                    .noneMatch(entry -> entry.item().equals(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.getId())),
                    "Expose storage only on the machine that already ejects its whole buffer " + machine.id);
        }
        if (efficiency) {
            AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
        }
        var fuel = new ChemicalStack(MekanismAPI.CHEMICAL_REGISTRY.getHolder(ResourceLocation.parse(machine.fuel)).orElseThrow(), machine.fuelAmount);
        var tanks = tile.getChemicalTanks(null).stream().filter(tank -> tank.isValid(fuel)).toList();
        tanks.getFirst().setStack(fuel);
        var water = tile.getFluidTanks(null).getFirst();
        if (machine != CompactGenerator.TURBINE) {
            int sampleWater = machine == CompactGenerator.NAQUADAH ? 2_000_000 : 32_000;
            water.setStack(new FluidStack(Fluids.WATER, Math.min(water.getCapacity(), sampleWater)));
        }
        int originalWater = water.getFluidAmount();
        long originalFuel = tanks.stream().mapToLong(IChemicalTank::getStored).sum();
        AddonPowerTest.tick(test, tile);
        long steamMade = machine == CompactGenerator.TURBINE ? 0 : steamOutput(tile, steamFor(machine)).getStored();
        test.assertTrue(machine == CompactGenerator.TURBINE || steamMade > 0, "Generate the reactor's native steam " + machine.id);
        return new Cycle(energy.getEnergy(), originalFuel - tanks.stream().mapToLong(IChemicalTank::getStored).sum(),
                originalWater - water.getFluidAmount(), steamMade);
    }

    private static void verifyFluidReadback(GameTestHelper test, String id, Fluid fluid, AutomationType filling) {
        var tile = AddonPowerTest.place(test, SOURCE, id);
        var tank = tile.getFluidTanks(null).getFirst();
        var energy = MekanismMachineSupport.energy(tile);
        int nativeCapacity = tank.getCapacity();
        long baseEnergy = energy.getMaxEnergy();
        if (filling == AutomationType.INTERNAL) {
            test.assertTrue(tank.insert(new FluidStack(fluid, 1), Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1,
                    "The condensate port remains output-only");
        }
        AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
        int expanded = nativeCapacity + nativeCapacity / 2;
        test.assertTrue(nativeCapacity > 1 && tank.getCapacity() == expanded && tank.insert(new FluidStack(fluid, expanded),
                Action.EXECUTE, filling).isEmpty(), "Fill the augmented tank through its original route " + id);
        energy.setEnergy(baseEnergy + 17);
        var restored = AddonPowerTest.reloadGenerator(test, tile);
        test.assertTrue(MachineUpgrades.augment(restored, 0).is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())
                        && restored.getFluidTanks(null).getFirst().getCapacity() == expanded
                        && MekanismMachineSupport.energy(restored).getEnergy() == baseEnergy + 17,
                "Keep the components, FE and fluid on reload " + id);
        MachineUpgrades.removeComponent(restored);
        restored = AddonPowerTest.reloadGenerator(test, restored);
        var restoredTank = restored.getFluidTanks(null).getFirst();
        var restoredBuffer = MekanismMachineSupport.energy(restored);
        test.assertTrue(restoredTank.getFluidAmount() == expanded && restoredTank.getCapacity() == nativeCapacity
                        && restoredTank.insert(new FluidStack(fluid, 1), Action.SIMULATE, filling).getAmount() == 1
                        && restoredBuffer.getMaxEnergy() == baseEnergy && restoredBuffer.getEnergy() == baseEnergy + 17
                        && restoredBuffer.extract(11, Action.EXECUTE, AutomationType.EXTERNAL) == 11,
                "Remove the component and preserve excess media and energy " + id);
    }

    private static ItemStack item(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)), count);
    }

    private record Cycle(long generated, long fuelUsed, int waterUsed, long steamMade) {
    }

    private enum CompactGenerator {
        TURBINE("compactmekanismmachines", "compact_industrial_turbine", "mekanism:steam", 16_000, ""),
        FUSION("compactmekanismmachinesplus", "compact_fusion_reactor", "mekanismgenerators:fusion_fuel", 100, "plasma_temp"),
        NAQUADAH("compactfusionhepheastusedition", "compact_naquadah_reactor", "mekanism_extras:naquadah_uranium_fuel", 100, "plasma_temperature");

        private final String mod;
        private final String id;
        private final String fuel;
        private final long fuelAmount;
        private final String temperatureTag;

        CompactGenerator(String mod, String path, String fuel, long fuelAmount, String temperatureTag) {
            this.mod = mod;
            this.id = mod + ":" + path;
            this.fuel = fuel;
            this.fuelAmount = fuelAmount;
            this.temperatureTag = temperatureTag;
        }
    }
}
