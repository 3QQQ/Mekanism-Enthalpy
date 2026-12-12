package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.IEvaporationSolar;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekanism.common.capabilities.heat.BasicHeatCapacitor;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import mekanism.common.registries.MekanismItems;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class AddonGeneratorTest {
    private static final BlockPos SOURCE = new BlockPos(2, 1, 8);
    private static final List<String> TIERS = List.of("advanced", "elite", "ultimate", "overclocked", "quantum", "dense", "multiversal");
    private static final String EVOLVED = "evolvedmekanism:";
    private static final String MORE = "mekmm:";
    private static final String ADVANCED_SOLAR = "mekanismadvancedgenerators:";
    private static final String GIZMO = "mekanismgizmo:";
    private static final String COMPACT_WIND = "compactmekanismmachines:compressed_wind_generator_x";
    private static final List<Integer> COMPRESSION = List.of(2, 8, 32, 128, 512, 2_048, 8_192, 32_768, 131_072, 532_480);
    private static final List<String> SOLAR_PANEL_TIERS =
            List.of("advanced", "hybrid", "ultimate", "quantum", "spectral", "singular", "light_absorbing", "photonic");

    private static List<String> evolvedMachines() {
        var names = new ArrayList<>(List.of(EVOLVED + "lunar_generator", EVOLVED + "basic_advanced_lunar_generator"));
        for (var type : List.of("solar", "lunar", "wind")) {
            for (var tier : TIERS) names.add(EVOLVED + tier + "_" + type + "_generator");
        }
        return names;
    }

    private static List<String> advancedSolarMachines() {
        var machines = new ArrayList<String>();
        for (String tier : SOLAR_PANEL_TIERS) {
            machines.add(ADVANCED_SOLAR + tier + "_solar_panel");
            machines.add(ADVANCED_SOLAR + "big_" + tier + "_solar_generator");
        }
        return machines;
    }

    private static TileEntityMekanism place(GameTestHelper test, String id) {
        return AddonPowerTest.place(test, SOURCE, id);
    }

    private static boolean hasMoreMachineGenerators() {
        return ModList.get().isLoaded("mekmm") && ModList.get().isLoaded("mekanismgenerators");
    }

    private static List<String> compactWindMachines() {
        return ModList.get().isLoaded("compactmekanismmachines")
                ? COMPRESSION.stream().map(tier -> COMPACT_WIND + tier).toList() : List.of();
    }

    private static void fit(GameTestHelper test, TileEntityMekanism tile) {
        AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack());
    }

    @GameTest(template = "power", batch = "generatorTiers")
    public static void finiteAddonGeneratorsRetainTheirRateCapacityAndParts(GameTestHelper test) {
        var machines = new ArrayList<String>();
        if (ModList.get().isLoaded("evolvedmekanism")) machines.addAll(evolvedMachines());
        if (ModList.get().isLoaded("mekanismadvancedgenerators")) machines.addAll(advancedSolarMachines());
        machines.addAll(compactWindMachines());
        if (ModList.get().isLoaded("mekanismgizmo")) machines.addAll(List.of(GIZMO + "wind_fusion", GIZMO + "heat_fusion"));
        if (hasMoreMachineGenerators()) {
            for (String kind : List.of("large_wind", "large_heat", "large_gas_burning", "solar_heat")) machines.add(MORE + kind + "_generator");
        }
        var level = test.getLevel();
        for (var id : machines) {
            var tile = place(test, id);
            var generator = (NativeGenerator.OutputLimit) tile;
            var energy = MekanismMachineSupport.energy(tile);
            AddonPowerTest.tick(test, tile);
            long base = energy.getMaxEnergy();
            long rate = generator.mekenthalpy$maxOutput();
            fit(test, tile);
            test.assertTrue(base > 0 && energy.getMaxEnergy() == base * 2 && generator.mekenthalpy$maxOutput() == rate * 2
                    && energy.insert(3, Action.SIMULATE, AutomationType.EXTERNAL) == 3, "Native output-only buffer and rate on " + id);
            var preview = MachineAugmentPreview.capture(tile);
            test.assertTrue(preview.mode() == MachineAugmentPreview.Mode.GENERATOR_OUTPUT && preview.export() == 2_000 && preview.capacity() == 2_000,
                    "The machine menu must show both installed effects " + id);
            energy.setEnergy(base + 17);
            var data = tile.saveWithFullMetadata(level.registryAccess());
            var restored = (TileEntityMekanism) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), data, level.registryAccess());
            test.assertTrue(restored != null && restored.getClass() == tile.getClass(), "Restore original addon tile type on " + id);
            level.setBlockEntity(restored);
            var buffer = MekanismMachineSupport.energy(restored);
            test.assertTrue(buffer.getEnergy() == base + 17 && buffer.getMaxEnergy() == base * 2
                    && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get()), "NBT readback " + id);
            test.assertTrue(MachineUpgrades.removeComponent(restored).is(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.get())
                    && buffer.getMaxEnergy() == base && buffer.getEnergy() == base + 17 && buffer.extract(11, Action.EXECUTE, AutomationType.EXTERNAL) == 11
                    && buffer.getEnergy() == base + 6, "Withdraw only eleven joules after reducing capacity " + id);
            LogUtils.getLogger().info("MKE_ADDON_GENERATOR_TIER {} native_j={} native_export={} restored_j={}", id, base, rate, base+17);
        }
        if (ModList.get().isLoaded("evolvedmekanism")) {
            for (var type : List.of("solar", "lunar", "wind")) {
                var creative = place(test, EVOLVED + "creative_" + type + "_generator");
                test.assertTrue(MachineUpgrades.installComponent(creative, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
                        == MachineUpgrades.InstallResult.WRONG_MACHINE, "Default finite storage rules on creative " + type);
            }
        }
        test.succeed();
    }

    @GameTest(template = "power", batch = "addonRenewables")
    public static void addonRenewablesThrottleRealDaylightMoonlightAndWind(GameTestHelper test) {
        var ids = new ArrayList<String>();
        if (ModList.get().isLoaded("evolvedmekanism")) ids.addAll(evolvedMachines());
        if (hasMoreMachineGenerators()) ids.add(MORE + "large_wind_generator");
        if (ModList.get().isLoaded("mekanismadvancedgenerators")) ids.addAll(advancedSolarMachines());
        ids.addAll(compactWindMachines());
        if (ModList.get().isLoaded("mekanismgizmo")) ids.add(GIZMO + "wind_fusion");
        for (var id : ids) {
            boolean moon = id.contains("lunar");
            test.setDayTime(moon ? 18_000 : 6_000);
            test.getLevel().updateSkyBrightness();
            var tile = place(test, id);
            var generator = (NativeGenerator.Renewable) tile;
            var buffer = MekanismMachineSupport.energy(tile);
            AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            if (id.equals(GIZMO + "wind_fusion")) {
                var wind = BuiltInRegistries.ITEM.get(ResourceLocation.parse("mekanismgenerators:wind_generator"));
                tile.getInventorySlots(null).getFirst().setStack(new ItemStack(wind, 2));
                if (ModList.get().isLoaded("compactmekanismmachines")) {
                    var compressed = BuiltInRegistries.ITEM.get(ResourceLocation.parse(COMPACT_WIND + 8));
                    tile.getInventorySlots(null).get(1).setStack(new ItemStack(compressed));
                }
            }
            long offered = 0;
            for (int i = 0; i < 45 && offered < 1; i++) {
                AddonPowerTest.tick(test, tile);
                offered = generator.mekenthalpy$lastProduction();
            }
            test.assertTrue(offered > 1, "Need a productive real tick on " + id + " at " + test.getLevel().getDayTime());
            AddonPowerTest.augment(test, tile, 0, EnthalpyItems.RENEWABLE_GENERATION_AUGMENT.toStack());
            buffer.setEnergy(0);
            AddonPowerTest.tick(test, tile);
            long boosted = offered + offered / 4;
            test.assertTrue(buffer.getEnergy() == boosted && generator.mekenthalpy$lastProduction() == boosted,
                    "The generation augment must preserve the addon tier and add its bonus once on " + id);
            AddonPowerTest.augment(test, tile, 1, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack());
            long cap = buffer.getMaxEnergy();
            long before = cap - cap / 4;
            buffer.setEnergy(before);
            AddonPowerTest.tick(test, tile);
            long actual = generator.mekenthalpy$lastProduction();
            long expected = Math.max(1, (long) (boosted * ((cap - before)/(double) cap)));
            test.assertTrue(actual == expected && buffer.getEnergy() == before + actual, "Throttle " + id + " offered=" + offered + " expected=" + expected + " got=" + actual);
            buffer.setEnergy(cap);
            AddonPowerTest.tick(test, tile);
            test.assertTrue(generator.mekenthalpy$lastProduction() == 0 && buffer.getEnergy() == cap, "Full bin must pause production " + id);
            if (id.equals(GIZMO + "wind_fusion")) {
                tile.getInventorySlots(null).getFirst().setStack(ItemStack.EMPTY);
                tile.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
                buffer.setEnergy(0);
                AddonPowerTest.tick(test, tile);
                test.assertTrue(generator.mekenthalpy$lastProduction() == 0 && buffer.isEmpty(), "An empty wind fusion must stay empty");
            }
            if (!id.contains("wind")) {
                test.setDayTime(moon ? 6_000 : 18_000);
                test.getLevel().updateSkyBrightness();
                buffer.setEnergy(0);
                AddonPowerTest.tick(test, tile);
                test.assertTrue(buffer.isEmpty() && generator.mekenthalpy$lastProduction() == 0, "Inactive half of the day " + id);
            }
            LogUtils.getLogger().info("MKE_ADDON_RENEWABLE {} potential={} boosted={} throttled={} full=0", id, offered, boosted, actual);
        }
        test.setDayTime(6_000);
        test.succeed();
    }

    @GameTest(template = "power", batch = "advancedSolarMoonlight")
    public static void advancedSolarPanelsShareMoonlightAndKeepPartsInCrafting(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekanismadvancedgenerators")) {
            test.succeed();
            return;
        }
        test.setDayTime(18_000);
        test.getLevel().updateSkyBrightness();
        var moon = EnthalpyItems.MOONLIGHT_GENERATION_AUGMENT;
        for (String id : advancedSolarMachines()) {
            var tile = place(test, id);
            var energy = MekanismMachineSupport.energy(tile);
            AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            AddonPowerTest.tick(test, tile);
            test.assertTrue(energy.isEmpty(), "Ordinary daylight generation sleeps at night " + id);
            AddonPowerTest.augment(test, tile, 0, moon.toStack());
            AddonPowerTest.tick(test, tile);
            long night = energy.getEnergy();
            test.assertTrue(night > 0 && ((NativeGenerator.Renewable) tile).mekenthalpy$lastProduction() == night
                    && (!(tile instanceof IEvaporationSolar solar) || !solar.canSeeSun()),
                    "The native FE counter must report night production without signalling daylight " + id);
            AddonPowerTest.augment(test, tile, 1, EnthalpyItems.RENEWABLE_GENERATION_AUGMENT.toStack());
            energy.setEnergy(0);
            AddonPowerTest.tick(test, tile);
            test.assertTrue(energy.getEnergy() == night + night / 4, "Wind and solar augment stacks once with moonlight " + id);
            LogUtils.getLogger().info("MKE_ADVANCED_SOLAR_MOONLIGHT_OK {} night_FE={} combined_FE={}", id, night, energy.getEnergy());
        }
        for (String path : List.of("creative_solar_panel", "big_creative_solar_generator")) {
            var creative = place(test, ADVANCED_SOLAR + path);
            test.assertTrue(MachineUpgrades.installComponent(creative, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
                    == MachineUpgrades.InstallResult.WRONG_MACHINE, "Ignore creative panels " + path);
        }
        verifyAdvancedPanelRecipes(test);
        test.setDayTime(6_000);
        test.getLevel().updateSkyBrightness();
        test.succeed();
    }

    private static void verifyAdvancedPanelRecipes(GameTestHelper test) {
        var level = test.getLevel();
        var small = place(test, ADVANCED_SOLAR + "advanced_solar_panel");
        var component = EnthalpyItems.HARDENED_INTEGRAL_COMPONENT;
        var augment = EnthalpyItems.MOONLIGHT_GENERATION_AUGMENT;
        AddonPowerTest.component(test, small, component.toStack());
        AddonPowerTest.augment(test, small, 0, augment.toStack());
        MekanismMachineSupport.energy(small).setEnergy(12_345);
        var donor = small.getBlockState().getBlock().asItem().getDefaultInstance();
        donor.applyComponents(small.collectComponents());
        MekanismMachineSupport.saveToDrop(small, donor);
        for (String recipe : List.of("hybrid_solar_panel", "big_advanced_solar_generator")) {
            var craft = (CraftingRecipe) level.getRecipeManager().byKey(ResourceLocation.parse(ADVANCED_SOLAR + recipe))
                    .orElseThrow().value();
            var ingredients = new ArrayList<>(craft.getIngredients().stream()
                    .map(item -> item.isEmpty() ? ItemStack.EMPTY : item.getItems()[0].copy()).toList());
            for (int i = 0; i < ingredients.size(); i++) {
                if (ingredients.get(i).is(donor.getItem())) {
                    ingredients.set(i, donor);
                    break;
                }
            }
            var grid = CraftingInput.of(3, 3, ingredients);
            test.assertTrue(craft.matches(grid, level), "The addon's registered recipe must accept the donor " + recipe);
            var output = craft.assemble(grid, level.registryAccess());
            test.assertTrue(MachineUpgrades.carriedPart(output, -1).is(component.get())
                    && MachineUpgrades.carriedPart(output, 0).is(augment.get())
                    && output.get(mekanism.common.registries.MekanismDataComponents.ATTACHED_ENERGY).containers().getFirst() == 12_345,
                    "The native solar upgrade must preserve the original parts and charge " + recipe);
            if (recipe.startsWith("big_")) {
                var recycle = (CraftingRecipe) level.getRecipeManager().byKey(ResourceLocation.parse(ADVANCED_SOLAR + recipe + "_recycling"))
                        .orElseThrow().value();
                var fitted = CraftingInput.of(1, 1, List.of(output));
                var blank = CraftingInput.of(1, 1, List.of(output.getItem().getDefaultInstance()));
                test.assertTrue(recycle.assemble(fitted, level.registryAccess()).isEmpty()
                                && recycle.assemble(blank, level.registryAccess()).getCount() == 4,
                        "Fitted panels cannot duplicate or lose their parts when recycled");
                var big = place(test, ADVANCED_SOLAR + recipe);
                var buffer = MekanismMachineSupport.energy(big);
                long nativeCapacity = buffer.getMaxEnergy();
                AddonPowerTest.component(test, big, component.toStack());
                buffer.setEnergy(nativeCapacity + 17);
                MachineUpgrades.removeComponent(big);
                var reserved = big.getBlockState().getBlock().asItem().getDefaultInstance();
                reserved.applyComponents(big.collectComponents());
                MekanismMachineSupport.saveToDrop(big, reserved);
                test.assertTrue(!MachineUpgrades.hasCarriedParts(reserved)
                                && recycle.assemble(CraftingInput.of(1, 1, List.of(reserved)), level.registryAccess()).isEmpty(),
                        "A reserve still needs protection after the component has been taken out");
            }
        }
        LogUtils.getLogger().info("MKE_ADVANCED_SOLAR_CRAFT_OK tier_and_big=12345FE recycle_blank=4");
    }

    @GameTest(template = "power", batch = "addonMoonlight")
    public static void evolvedSolarTiersCanGenerateByMoonlight(GameTestHelper test) {
        if (!ModList.get().isLoaded("evolvedmekanism")) {
            test.succeed();
            return;
        }
        test.setDayTime(18_000);
        test.getLevel().updateSkyBrightness();
        var augment = EnthalpyItems.MOONLIGHT_GENERATION_AUGMENT;
        for (String tier : TIERS) {
            var tile = place(test, EVOLVED + tier + "_solar_generator");
            var buffer = MekanismMachineSupport.energy(tile);
            AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            AddonPowerTest.tick(test, tile);
            test.assertTrue(buffer.isEmpty(), "The finite solar tier starts with its native night behavior " + tier);
            AddonPowerTest.augment(test, tile, 0, augment.toStack());
            AddonPowerTest.tick(test, tile);
            long produced = buffer.getEnergy();
            test.assertTrue(produced > 0 && ((NativeGenerator.Renewable) tile).mekenthalpy$lastProduction() == produced
                    && !((IEvaporationSolar) tile).canSeeSun(), "Solar tier must generate by moonlight while reporting actual daylight " + tier);
            var restored = AddonPowerTest.reloadGenerator(test, tile);
            test.assertTrue(MachineUpgrades.augment(restored, 0).is(augment.get())
                    && MekanismMachineSupport.energy(restored).getEnergy() == produced, "Retain the part and exact charge " + tier);
            test.assertTrue(MachineUpgrades.removeAugment(restored, 0).is(augment.get()), "Moonlight part can be recovered");
            MekanismMachineSupport.energy(restored).setEnergy(0);
            AddonPowerTest.tick(test, restored);
            test.assertTrue(MekanismMachineSupport.energy(restored).isEmpty(), "Removing the part stops solar power at night");
            LogUtils.getLogger().info("MKE_EVOLVED_MOONLIGHT_OK {} night_FE={}", tier, produced);
        }
        var lunar = place(test, EVOLVED + "elite_lunar_generator");
        AddonPowerTest.component(test, lunar, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        test.assertTrue(MachineUpgrades.installAugment(lunar, 0, augment.toStack()) == MachineUpgrades.InstallResult.WRONG_MACHINE
                && new MachineUpgrades.AugmentCatalogue(lunar).entries().stream()
                    .noneMatch(entry -> entry.item().equals(augment.getId())),
                "Lunar generators use their own cycle and the catalogue must omit the solar night adapter");
        test.setDayTime(6_000);
        test.getLevel().updateSkyBrightness();
        test.succeed();
    }

    @GameTest(template = "power", batch = "addonFuelAugments")
    public static void moreMachineThermalAndFuelAugmentsSettleAtTheNativePorts(GameTestHelper test) {
        if (!hasMoreMachineGenerators()) {
            test.succeed();
            return;
        }
        var heat = place(test, MORE + "large_heat_generator");
        var lava = heat.getFluidTanks(null).getFirst();
        lava.setStack(new FluidStack(Fluids.LAVA, 16_000));
        for (int i = 0; i < 120; i++) AddonPowerTest.tick(test, heat);
        NativeGeneratorEfficiencyTest.compareHeatTick(test, heat, "more_machine_large_heat");
        verifyWorkingFluidCapacity(test, "large_heat_generator", Fluids.LAVA);
        verifyWorkingFluidCapacity(test, "solar_heat_generator", Fluids.WATER);
        verifyLargeGasAugments(test);
        test.succeed();
    }

    @GameTest(template = "power", batch = "addonSolarHeatEfficiency")
    public static void solarHeatEfficiencyKeepsOneNativeGenerationPlan(GameTestHelper test) {
        var augment = EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT;
        AddonPowerTest.checkGeneratorRecipe(test, augment.toStack());
        if (!hasMoreMachineGenerators()) {
            test.succeed();
            return;
        }
        String machine = MORE + "solar_heat_generator";
        var nativeResult = runSolarHeatCycle(test, place(test, machine), 1_000_000);
        var tile = place(test, machine);
        AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        test.assertTrue(new MachineUpgrades.AugmentCatalogue(tile).entries().stream().anyMatch(entry -> entry.item().equals(augment.getId())),
                "The original components tab must list the efficiency augment on the solar heat generator");
        AddonPowerTest.augment(test, tile, 0, augment.toStack());
        var efficient = runSolarHeatCycle(test, tile, 1_000_000);
        test.assertTrue(nativeResult.generated > 0 && efficient.generated > nativeResult.generated
                        && efficient.generated >= nativeResult.generated + nativeResult.generated / 4
                        && efficient.generated <= nativeResult.generated + nativeResult.generated / 4 + 2
                        && efficient.fluidUsed == 100 && efficient.fluidUsed == nativeResult.fluidUsed
                        && efficient.chemicalUsed == 20 && efficient.heated == 20
                        && efficient.chemicalUsed == nativeResult.chemicalUsed && efficient.heated == nativeResult.heated,
                "The same working water and cold coolant should yield more FE and the same heated coolant: " + nativeResult + " -> " + efficient);

        var restored = AddonPowerTest.reloadGenerator(test, tile);
        test.assertTrue(MachineUpgrades.augment(restored, 0).is(augment.get())
                        && MekanismMachineSupport.energy(restored).getEnergy() == MekanismMachineSupport.energy(tile).getEnergy()
                        && solarHeatCoolant(restored, MekanismChemicals.SUPERHEATED_SODIUM.asStack(1)).getStored() == efficient.heated,
                "Saved FE, heated coolant and the installed part must survive readback");
        for (int headroom : List.of(0, 1)) {
            var blocked = runSolarHeatCycle(test, restored, headroom);
            test.assertTrue(blocked.equals(new Result(0, 0, 0, 0)),
                    "A full or nearly full buffer rejects the complete plan before debiting any working fluid or coolant: " + blocked);
        }
        test.assertTrue(MachineUpgrades.removeAugment(restored, 0).is(augment.get()), "Recover the installed augment");
        var unaugmented = runSolarHeatCycle(test, restored, 1_000_000);
        test.assertTrue(unaugmented.equals(nativeResult), "Removing the augment restores the native plan: " + unaugmented);
        LogUtils.getLogger().info("MKE_MORE_SOLAR_HEAT_EFFICIENCY plain_fe={} boosted_fe={} water={} sodium={} hot={}",
                nativeResult.generated, efficient.generated, efficient.fluidUsed, efficient.chemicalUsed, efficient.heated);
        test.succeed();
    }

    private static Result runSolarHeatCycle(GameTestHelper test, TileEntityMekanism tile, long headroom) {
        var fluids = tile.getFluidTanks(null).getFirst();
        var cold = solarHeatCoolant(tile, MekanismChemicals.SODIUM.asStack(1));
        var hot = solarHeatCoolant(tile, MekanismChemicals.SUPERHEATED_SODIUM.asStack(1));
        var heat = (BasicHeatCapacitor) tile.getHeatCapacitors(null).getFirst();
        var energy = MekanismMachineSupport.energy(tile);
        fluids.setStack(new FluidStack(Fluids.WATER, 6_000));
        cold.setStack(MekanismChemicals.SODIUM.asStack(20));
        hot.setStack(ChemicalStack.EMPTY);
        heat.setHeat(heat.getHeatCapacity() * 2_000);
        long before = energy.getMaxEnergy() - headroom;
        energy.setEnergy(before);
        AddonPowerTest.tick(test, tile);
        return new Result(energy.getEnergy() - before, 6_000 - fluids.getFluidAmount(), 20 - cold.getStored(), hot.getStored());
    }

    private static IChemicalTank solarHeatCoolant(TileEntityMekanism tile, ChemicalStack coolant) {
        return tile.getChemicalTanks(null).stream().filter(tank -> tank.isValid(coolant)).findFirst().orElseThrow();
    }

    @GameTest(template = "power", batch = "addonSolarHeatCoolant")
    public static void solarHeatKeepsBothCoolantTankRolesWithCapacityAugment(GameTestHelper test) {
        if (!hasMoreMachineGenerators()) {
            test.succeed();
            return;
        }
        var tile = place(test, MORE + "solar_heat_generator");
        var sodium = MekanismChemicals.SODIUM.asStack(1);
        var superheated = MekanismChemicals.SUPERHEATED_SODIUM.asStack(1);
        var cold = solarHeatCoolant(tile, sodium);
        var hot = solarHeatCoolant(tile, superheated);
        long original = cold.getCapacity();
        long expanded = original + original / 2;
        AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.toStack());
        test.assertTrue(cold.getCapacity() == expanded && hot.getCapacity() == expanded
                        && cold.insert(sodium.copyWithAmount(expanded), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                        && cold.extract(1, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty()
                        && hot.insert(superheated, Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1
                        && hot.insert(superheated.copyWithAmount(expanded), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                "Cold coolant must remain input-only and hot coolant output-only");
        test.assertTrue(MachineUpgrades.removeAugment(tile, 0).is(EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.get()), "Remove the coolant capacity augment");
        var restored = AddonPowerTest.reloadGenerator(test, tile);
        var restoredCold = solarHeatCoolant(restored, sodium);
        var restoredHot = solarHeatCoolant(restored, superheated);
        test.assertTrue(restoredCold.getCapacity() == original && restoredCold.getStored() == expanded
                        && restoredHot.getCapacity() == original && restoredHot.getStored() == expanded
                        && restoredHot.extract(1, Action.EXECUTE, AutomationType.EXTERNAL).getAmount() == 1
                        && restoredCold.insert(sodium, Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1,
                "Keep both coolants over capacity and let the native output drain");
        LogUtils.getLogger().info("MKE_SOLAR_COOLANT_TANKS_OK {} -> {} per tank", original, expanded);
        test.succeed();
    }

    private static void verifyWorkingFluidCapacity(GameTestHelper test, String generator, net.minecraft.world.level.material.Fluid fluid) {
        var tile = place(test, MORE + generator);
        var tank = tile.getFluidTanks(null).getFirst();
        int nativeCapacity = tank.getCapacity();
        AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        var augment = EnthalpyItems.FLUID_CAPACITY_AUGMENT;
        AddonPowerTest.augment(test, tile, 0, augment.toStack());
        int expanded = nativeCapacity + nativeCapacity / 2;
        test.assertTrue(tank.getCapacity() == expanded && tank.insert(new FluidStack(fluid, expanded),
                        Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(), "Expanded input tank exposed by " + generator);
        MachineUpgrades.removeAugment(tile, 0);
        var restored = AddonPowerTest.reloadGenerator(test, tile).getFluidTanks(null).getFirst();
        test.assertTrue(restored.getCapacity() == nativeCapacity && restored.getFluidAmount() == expanded
                        && restored.insert(new FluidStack(fluid, 1), Action.SIMULATE, AutomationType.EXTERNAL).getAmount() == 1,
                "Removing the part preserves above-capacity working fluid " + generator);
        LogUtils.getLogger().info("MKE_MORE_FLUID_CAPACITY_OK {} {} -> {} stored={}", generator, nativeCapacity, expanded, restored.getFluidAmount());
    }

    private static void verifyLargeGasAugments(GameTestHelper test) {
        var ethene = MekanismChemicals.ETHENE.asStack(1_500);
        long nativeUnit = ethene.getData(IMekanismDataMapTypes.INSTANCE.chemicalFuel()).energyPerTick();
        var normal = largeGasTick(test, ethene, false);
        var efficient = largeGasTick(test, ethene, true);
        long efficientUnit = nativeUnit + nativeUnit / 4;
        test.assertTrue(normal.generated > 0 && normal.generated % nativeUnit == 0
                        && efficient.generated == normal.generated / nativeUnit * efficientUnit
                        && efficient.chemicalUsed == normal.chemicalUsed,
                "The same internal ethene burn budget must credit more FE with the augment");

        var hydrogen = MekanismChemicals.HYDROGEN.asStack(1_500);
        var plainHydrogen = largeGasTick(test, hydrogen, false);
        var fittedHydrogen = largeGasTick(test, hydrogen, true);
        test.assertTrue(plainHydrogen.generated > 0 && plainHydrogen.equals(fittedHydrogen),
                "Ethene efficiency preserves the original hydrogen production and fuel debit");

        var gas = place(test, MORE + "large_gas_burning_generator");
        var tank = gas.getChemicalTanks(null).getFirst();
        var buffer = MekanismMachineSupport.energy(gas);
        AddonPowerTest.component(test, gas, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, gas, 0, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
        AddonPowerTest.augment(test, gas, 1, EnthalpyItems.GAS_BURN_RATE_AUGMENT.toStack());
        tank.setStack(ethene);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(buffer.getEnergy() > efficient.generated, "Adding the pressure augment increases the amount that can be burned");

        long stored = tank.getStored();
        buffer.setEnergy(buffer.getMaxEnergy() - efficientUnit);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(buffer.getEnergy() == buffer.getMaxEnergy()
                        && ((NativeGenerator.Gas) gas).mekenthalpy$lastEfficientGasProduction() == efficientUnit
                        && stored - tank.getStored() <= 1,
                "The final post-addon budget fits exactly one internal burn tick and does not over-debit it");
        stored = tank.getStored();
        buffer.setEnergy(buffer.getMaxEnergy() - efficientUnit + 1);
        AddonPowerTest.tick(test, gas);
        test.assertTrue(tank.getStored() == stored && buffer.getEnergy() == buffer.getMaxEnergy() - efficientUnit + 1,
                "The exact preview stops before debiting an internal tick when one FE is missing");
        LogUtils.getLogger().info("MKE_MORE_GAS_AUGMENTS_OK ethene={} boosted={} hydrogen={} post_multiplier_cap={}",
                normal.generated, efficient.generated, fittedHydrogen.generated, efficientUnit);
    }

    private static Result largeGasTick(GameTestHelper test, ChemicalStack fuel, boolean efficient) {
        var tile = place(test, MORE + "large_gas_burning_generator");
        if (efficient) {
            AddonPowerTest.component(test, tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
        }
        var tank = tile.getChemicalTanks(null).getFirst();
        tank.setStack(fuel);
        AddonPowerTest.tick(test, tile);
        return new Result(MekanismMachineSupport.energy(tile).getEnergy(), 0, fuel.getAmount() - tank.getStored(), 0);
    }

    @GameTest(template = "power", batch = "addonFuel")
    public static void moreMachineFuelCoolantAndRealPowerOutletBalance(GameTestHelper test) {
        if (!hasMoreMachineGenerators()) { test.succeed(); return; }
        for (var type : List.of("large_heat", "large_gas_burning", "solar_heat")) {
            Result plain = cycle(test, type, false);
            Result fitted = cycle(test, type, true);
            test.assertTrue(plain.equals(fitted) && plain.generated > 0 && (plain.fluidUsed > 0 || plain.chemicalUsed > 0), "Native fuel/heat conversion " + type + ": " + plain + " vs " + fitted);
            LogUtils.getLogger().info("MKE_MORE_GENERATION {} generated_j={} fluid_used={} chemical_used={} heated={}", type, plain.generated, plain.fluidUsed, plain.chemicalUsed, plain.heated);
        }
        var wind = place(test, MORE + "large_wind_generator");
        BlockPos outlet = wind.getBlockPos().relative(wind.getDirection(), 4);
        var receiver = (TileEntityMekanism) placeAbsolute(test, outlet, "mekanism:ultimate_energy_cube");
        AddonPowerTest.inputOnly(receiver);
        var received = MekanismMachineSupport.energy(receiver);
        var buffer = MekanismMachineSupport.energy(wind);
        var gen = (NativeGenerator.OutputLimit) wind;
        long nativeRate = gen.mekenthalpy$maxOutput();
        buffer.setEnergy(buffer.getMaxEnergy());
        AddonPowerTest.tick(test, wind);
        long plain = received.getEnergy();
        fit(test, wind);
        received.setEnergy(0);
        buffer.setEnergy(buffer.getMaxEnergy());
        long before = buffer.getEnergy();
        AddonPowerTest.tick(test, wind);
        long delivered = received.getEnergy();
        test.assertTrue(plain == nativeRate && plain > 0 && delivered == plain * 2
                && buffer.getEnergy() == before - delivered + ((NativeGenerator.Renewable) wind).mekenthalpy$lastProduction(), "Large wind output from the native offset port " + plain + "/" + delivered);
        LogUtils.getLogger().info("MKE_LARGE_WIND_OUTLET plain_j={} coil_j={} offset=4", plain, delivered);
        test.succeed();
    }

    private record Result(long generated, int fluidUsed, long chemicalUsed, long heated) {}

    private static Result cycle(GameTestHelper test, String type, boolean fitted) {
        var tile = place(test, MORE + type + "_generator");
        if (fitted) {
            fit(test, tile);
            test.assertTrue(MachineUpgrades.installAugment(tile, 1, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack()) == MachineUpgrades.InstallResult.WRONG_MACHINE,
                    "The native fuel/conversion plan controls production on " + type);
        }
        var fluid = tile.getFluidTanks(null);
        var chem = tile.getChemicalTanks(null);
        var energy = MekanismMachineSupport.energy(tile);
        IChemicalTank input = null;
        IChemicalTank output = null;
        if (type.equals("large_heat")) {
            fluid.getFirst().setStack(new FluidStack(Fluids.LAVA, 16_000));
        } else if (type.equals("large_gas_burning")) {
            input = chem.getFirst();
            input.setStack(MekanismChemicals.ETHENE.asStack(1_500));
        } else {
            fluid.getFirst().setStack(new FluidStack(Fluids.WATER, 6_000));
            input = solarHeatCoolant(tile, MekanismChemicals.SODIUM.asStack(1));
            output = solarHeatCoolant(tile, MekanismChemicals.SUPERHEATED_SODIUM.asStack(1));
            input.setStack(MekanismChemicals.SODIUM.asStack(20));
            var heat = (BasicHeatCapacitor) tile.getHeatCapacitors(null).getFirst();
            heat.setHeat(heat.getHeatCapacity() * 4_000);
        }
        int startFluid = fluid.isEmpty() ? 0 : fluid.getFirst().getFluidAmount();
        long startChemical = input == null ? 0 : input.getStored();
        // Equal headroom keeps the native conversion plan identical with larger storage.
        long headroom = Math.min(1_000_000, energy.getMaxEnergy());
        long startEnergy = energy.getMaxEnergy() - headroom;
        energy.setEnergy(startEnergy);
        int ticks = type.equals("large_heat") ? 12 : 1;
        for (int i = 0; i < ticks; i++) AddonPowerTest.tick(test, tile);
        long used = startChemical - (input == null ? 0 : input.getStored());
        long heated = output == null ? 0 : output.getStored();
        var result = new Result(energy.getEnergy() - startEnergy, startFluid - (fluid.isEmpty() ? 0 : fluid.getFirst().getFluidAmount()), used, heated);
        if (output != null) test.assertTrue(used == heated && result.fluidUsed == 100, "Input coolant, heated coolant and working water must balance: " + result);
        long left = input == null ? 0 : input.getStored();
        int water = fluid.isEmpty() ? 0 : fluid.getFirst().getFluidAmount();
        energy.setEnergy(energy.getMaxEnergy());
        AddonPowerTest.tick(test, tile);
        test.assertTrue(energy.getEnergy() == energy.getMaxEnergy() && (input == null || input.getStored() == left)
                && (fluid.isEmpty() || fluid.getFirst().getFluidAmount() == water), "A full generator must preserve working fluid and fuel " + type);
        return result;
    }

    private static BlockEntity placeAbsolute(GameTestHelper test, BlockPos pos, String id) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow().defaultBlockState());
        return level.getBlockEntity(pos);
    }

    @GameTest(template = "power", batch = "generatorCrafting")
    public static void generatorUpgradeRecipesKeepChargeAndReturnConflictingInputs(GameTestHelper test) {
        if (!ModList.get().isLoaded("evolvedmekanism")) { test.succeed(); return; }
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        try {
            var pos = test.absolutePos(SOURCE).atY(100);
            for (var kind : List.of("solar", "lunar", "wind")) {
                String first = kind.equals("lunar") ? EVOLVED + "basic_advanced_lunar_generator"
                        : "mekanismgenerators:" + (kind.equals("solar") ? "advanced_solar" : "wind") + "_generator";
                var tile = (TileEntityMekanism) placeAbsolute(test, pos, first);
                fit(test, tile);
                var buffer = MekanismMachineSupport.energy(tile);
                tile.setCustomName(Component.literal("QA craft generator"));
                long stock = buffer.getMaxEnergy() / 2 + 11;
                buffer.setEnergy(stock);
                var battery = MekanismItems.ENERGY_TABLET.get().getDefaultInstance();
                battery.set(DataComponents.CUSTOM_NAME, Component.literal("MKE generation QA"));
                var batteryEnergy = mekanism.common.util.StorageUtils.getEnergyContainer(battery, 0);
                batteryEnergy.setEnergy(kind.equals("solar") ? 0 : batteryEnergy.getMaxEnergy());
                tile.getInventorySlots(null).getFirst().setStack(battery);
                for (var tier : TIERS) {
                    String target = EVOLVED + tier + "_" + kind + "_generator";
                    var drop = NativeStorageHoldingTest.dismantle(test, tile);
                    var crafted = craft(test, EVOLVED + kind + "_generators/" + tier + "_generator", first, List.of(drop));
                    test.assertTrue(!crafted.isEmpty() && BuiltInRegistries.ITEM.getKey(crafted.getItem()).toString().equals(target), "Workbench recipe " + target);
                    tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, crafted);
                    test.assertTrue(MekanismMachineSupport.energy(tile).getEnergy() == stock && MachineUpgrades.component(tile).is(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.get())
                            && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get())
                            && Component.literal("QA craft generator").equals(tile.getCustomName()) && ItemStack.matches(tile.getInventorySlots(null).getFirst().getStack(), battery), "Placed " + target + " expected_j=" + stock + " actual_j=" + MekanismMachineSupport.energy(tile).getEnergy() + " slot=" + tile.getInventorySlots(null).getFirst().getStack() + " component=" + MachineUpgrades.component(tile) + " augment=" + MachineUpgrades.augment(tile, 0));
                    first = target;
                }
                var last = NativeStorageHoldingTest.dismantle(test, tile);
                test.assertTrue(craft(test, EVOLVED + kind + "_generators/creative_generator", first, List.of(last)).isEmpty(), "Keep fitted parts on creative conversion");
                test.assertTrue(!craft(test, EVOLVED + kind + "_generators/creative_generator", first, List.of(last.getItem().getDefaultInstance())).isEmpty(), "Plain creative recipe " + kind);
                LogUtils.getLogger().info("MKE_GENERATOR_CRAFT {} tiers=7 stored_j={} named_battery=1", kind, stock);
            }
            var tile = (TileEntityMekanism) placeAbsolute(test, pos, EVOLVED + "lunar_generator");
            fit(test, tile);
            long base = MekanismMachineSupport.energy(tile).getMaxEnergy() / 2;
            MekanismMachineSupport.energy(tile).setEnergy(base + 73);
            var fitted = NativeStorageHoldingTest.dismantle(test, tile);
            var bareTile = (TileEntityMekanism) placeAbsolute(test, pos, EVOLVED + "lunar_generator");
            MekanismMachineSupport.energy(bareTile).setEnergy(19);
            var bare = NativeStorageHoldingTest.dismantle(test, bareTile);
            var plain = bare.getItem().getDefaultInstance();
            String recipe = EVOLVED + "lunar_generators/basic_advanced_generator";
            var single = craft(test, recipe, EVOLVED + "lunar_generator", List.of(bare, plain, fitted, plain));
            test.assertTrue(!single.isEmpty(), "Four lunar panels can combine with one fitted donor");
            var combined = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, single);
            test.assertTrue(MekanismMachineSupport.energy(combined).getEnergy() == base + 92
                    && MachineUpgrades.augment(combined, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get()), "Combine all stored charge, including carried reserve");
            test.assertTrue(craft(test, recipe, EVOLVED + "lunar_generator", List.of(fitted, bare, fitted.copy(), plain)).isEmpty()
                    && MachineUpgrades.hasCarriedParts(fitted) && fitted.getCount() == 1, "An occupied component socket cannot consume two donors");
            var loose = plain.copy();
            test.assertTrue(MachineUpgrades.installCarriedPart(level, loose, -1, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED
                    && MachineUpgrades.installCarriedPart(level, loose, 1, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED, "Prepare a second socket");
            MachineUpgrades.removeCarriedPart(level, loose, -1);
            var merged = craft(test, recipe, EVOLVED + "lunar_generator", List.of(plain, fitted, loose, bare));
            test.assertTrue(MachineUpgrades.carriedPart(merged, 1).is(EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.get()) &&
                    MachineUpgrades.carriedPart(merged, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get()), "Keep two different occupied donor sockets");
            var saturated = bare.copy();
            saturated.set(mekanism.common.registries.MekanismDataComponents.ATTACHED_ENERGY, new mekanism.common.attachments.containers.energy.AttachedEnergy(List.of(Long.MAX_VALUE)));
            test.assertTrue(craft(test, recipe, EVOLVED + "lunar_generator", List.of(saturated, bare, plain, loose)).isEmpty(), "Refuse an unrepresentable combined charge");
            LogUtils.getLogger().info("MKE_GENERATOR_COMBINE_OK four_sources stored_j={} conflicting_parts_rejected=true", base + 92);
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    @GameTest(template = "power", batch = "generatorInstallers")
    public static void installedGeneratorTiersCarryNativeAndEnthalpyState(GameTestHelper test) {
        if (!ModList.get().isLoaded("evolvedmekanism")) { test.succeed(); return; }
        var level = test.getLevel();
        var player = InnovationEquipmentTest.player(test);
        var operator = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        operator.setUUID(player.getUUID());
        var pos = test.absolutePos(SOURCE).atY(111);
        try {
            for (var kind : List.of("solar", "wind", "lunar")) {
                for (boolean max : List.of(false, true)) {
                    var start = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(EVOLVED + "advanced_" + kind + "_generator")).orElseThrow().getDefaultInstance();
                    var tile = (TileEntityMekanism) NativeStorageHoldingTest.place(test, player, pos, start);
                    fit(test, tile);
                    var energy = MekanismMachineSupport.energy(tile);
                    long stock = energy.getMaxEnergy() / 2 + 61;
                    energy.setEnergy(stock);
                    var battery = MekanismItems.ENERGY_TABLET.get().getDefaultInstance();
                    battery.set(DataComponents.CUSTOM_NAME, Component.literal("Installer battery"));
                    tile.getInventorySlots(null).getFirst().setStack(battery);
                    Direction facing = tile.getDirection();
                    tile.setCustomName(Component.literal("QA generator"));
                    tile.setOwnerUUID(player.getUUID());
                    tile.getSecurity().setMode(mekanism.api.security.SecurityMode.PRIVATE);
                    tile.setControlType(mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl.HIGH);
                    tile.getComponent().addUpgrades(mekanism.api.Upgrade.MUFFLING, 1);
                    for (var tier : max ? List.of("multiversal") : TIERS.subList(1, TIERS.size())) {
                        var installer = max ? EVOLVED + "max_tier_installer" : (List.of("elite","ultimate").contains(tier) ? "mekanism:" : EVOLVED) + tier + "_tier_installer";
                        var item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(installer)).orElseThrow().getDefaultInstance();
                        tile = (TileEntityMekanism) NativeStorageHoldingTest.upgrade(test, operator, pos, item);
                        var id = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
                        test.assertTrue(id.toString().equals(EVOLVED + tier + "_" + kind + "_generator") && tile.getDirection() == facing
                                && Component.literal("QA generator").equals(tile.getCustomName()) && player.getUUID().equals(tile.getOwnerUUID())
                                && tile.getSecurity().getMode() == mekanism.api.security.SecurityMode.PRIVATE && tile.getControlType() == mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl.HIGH
                                && tile.getComponent().getUpgrades(mekanism.api.Upgrade.MUFFLING) == 1
                                && MekanismMachineSupport.energy(tile).getEnergy() == stock && ItemStack.matches(tile.getInventorySlots(null).getFirst().getStack(), battery)
                                && MachineUpgrades.augment(tile, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get())
                                && MachineUpgrades.component(tile).is(EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.get()), "Installer " + installer + " on " + id + " J=" + MekanismMachineSupport.energy(tile).getEnergy() + " name=" + tile.getCustomName() + " mode=" + tile.getSecurity().getMode() + " redstone=" + tile.getControlType() + " muffling=" + tile.getComponent().getUpgrades(mekanism.api.Upgrade.MUFFLING));
                    }
                    var creative = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(EVOLVED + "creative_tier_installer")).orElseThrow().getDefaultInstance();
                    operator.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, creative);
                    var result = creative.useOn(new net.minecraft.world.item.context.UseOnContext(operator, net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), Direction.SOUTH, pos, false)));
                    test.assertTrue(!result.consumesAction() && operator.getMainHandItem().getCount() == 1 && level.getBlockEntity(pos) == tile, "Terminal tier keeps its machine and unused installer");
                    NativeStorageHoldingTest.dismantle(test, tile);
                    test.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(pos).inflate(2),
                            e -> ItemStack.isSameItemSameComponents(e.getItem(), battery)).isEmpty(), "Installer must never eject a copied battery");
                    LogUtils.getLogger().info("MKE_GENERATOR_INSTALLER {} route={} retained_j={} named_battery=1", kind, max ? "max" : "tier_by_tier", stock);
                }
            }
            test.succeed();
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static ItemStack craft(GameTestHelper test, String id, String donor, List<ItemStack> sources) {
        var level = test.getLevel();
        var recipe = (CraftingRecipe) level.getRecipeManager().byKey(ResourceLocation.parse(id)).orElseThrow().value();
        var ingredients = new ArrayList<ItemStack>();
        int index = 0;
        var donorItem = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(donor)).orElseThrow();
        for (var ingredient : recipe.getIngredients()) {
            ItemStack stack = ingredient.getItems()[0].copy();
            ingredients.add(stack.is(donorItem) ? sources.get(index++).copy() : stack);
        }
        var grid = CraftingInput.of(3, 3, ingredients);
        test.assertTrue(index == sources.size(), "Every keyed donor must be in the real recipe " + id);
        var plain = CraftingInput.of(3, 3, ingredients.stream().map(s -> s.isEmpty() ? ItemStack.EMPTY : s.getItem().getDefaultInstance()).toList());
        test.assertTrue(recipe.matches(plain, level), "Check the unmodified recipe pattern " + id);
        return recipe.matches(grid, level) ? recipe.assemble(grid, level.registryAccess()) : ItemStack.EMPTY;
    }
}
