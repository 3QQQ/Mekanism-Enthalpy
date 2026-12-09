package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.IChemicalTank;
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

    private static List<String> evolvedMachines() {
        var names = new ArrayList<>(List.of(EVOLVED + "lunar_generator", EVOLVED + "basic_advanced_lunar_generator"));
        for (var type : List.of("solar", "lunar", "wind")) {
            for (var tier : TIERS) names.add(EVOLVED + tier + "_" + type + "_generator");
        }
        return names;
    }

    private static TileEntityMekanism place(GameTestHelper test, String id) {
        return AddonPowerTest.place(test, SOURCE, id);
    }

    private static void fit(GameTestHelper test, TileEntityMekanism tile) {
        AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
        AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack());
    }

    @GameTest(template = "power", batch = "generatorTiers")
    public static void finiteAddonGeneratorsRetainTheirRateCapacityAndParts(GameTestHelper test) {
        var machines = new ArrayList<String>();
        if (ModList.get().isLoaded("evolvedmekanism")) machines.addAll(evolvedMachines());
        if (ModList.get().isLoaded("mekmm")) {
            for (String kind : List.of("large_wind", "large_heat", "large_gas_burning", "solar_heat")) machines.add(MORE + kind + "_generator");
        }
        var level = test.getLevel();
        for (var id : machines) {
            var tile = place(test, id);
            var generator = (NativeGenerator) tile;
            var energy = MekanismMachineSupport.energy(tile);
            AddonPowerTest.tick(test, tile);
            long base = energy.getMaxEnergy();
            long rate = generator.getMaxOutput();
            fit(test, tile);
            test.assertTrue(base > 0 && energy.getMaxEnergy() == base * 2 && generator.getMaxOutput() == rate * 2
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
        if (ModList.get().isLoaded("mekmm")) ids.add(MORE + "large_wind_generator");
        for (var id : ids) {
            boolean moon = id.contains("lunar");
            test.setDayTime(moon ? 18_000 : 6_000);
            test.getLevel().updateSkyBrightness();
            var tile = place(test, id);
            var generator = (NativeGenerator.Renewable) tile;
            var buffer = MekanismMachineSupport.energy(tile);
            AddonPowerTest.component(test, tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack());
            long offered = 0;
            for (int i = 0; i < 45 && offered < 1; i++) {
                AddonPowerTest.tick(test, tile);
                offered = generator.mekenthalpy$lastProduction();
            }
            test.assertTrue(offered > 1, "Need a productive real tick on " + id + " at " + test.getLevel().getDayTime());
            AddonPowerTest.augment(test, tile, 0, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack());
            long cap = buffer.getMaxEnergy();
            long before = cap - cap / 4;
            buffer.setEnergy(before);
            AddonPowerTest.tick(test, tile);
            long actual = generator.mekenthalpy$lastProduction();
            long expected = Math.max(1, (long) (offered * ((cap - before)/(double) cap)));
            test.assertTrue(actual == expected && buffer.getEnergy() == before + actual, "Throttle " + id + " offered=" + offered + " expected=" + expected + " got=" + actual);
            buffer.setEnergy(cap);
            AddonPowerTest.tick(test, tile);
            test.assertTrue(generator.mekenthalpy$lastProduction() == 0 && buffer.getEnergy() == cap, "Full bin must pause production " + id);
            if (!id.contains("wind")) {
                test.setDayTime(moon ? 6_000 : 18_000);
                test.getLevel().updateSkyBrightness();
                buffer.setEnergy(0);
                AddonPowerTest.tick(test, tile);
                test.assertTrue(buffer.isEmpty() && generator.mekenthalpy$lastProduction() == 0, "Inactive half of the day " + id);
            }
            LogUtils.getLogger().info("MKE_ADDON_RENEWABLE {} potential={} throttled={} full=0", id, offered, actual);
        }
        test.setDayTime(6_000);
        test.succeed();
    }

    @GameTest(template = "power", batch = "addonFuel")
    public static void moreMachineFuelCoolantAndRealPowerOutletBalance(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekmm")) { test.succeed(); return; }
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
        var gen = (NativeGenerator) wind;
        long nativeRate = gen.getMaxOutput();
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
            for (var tank : chem) {
                if (tank.isValid(MekanismChemicals.SODIUM.asStack(1))) input = tank;
                if (tank.isValid(MekanismChemicals.SUPERHEATED_SODIUM.asStack(1))) output = tank;
            }
            test.assertTrue(input != null && output != null && input != output, "Real cold and hot sodium tanks");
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
