package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.menu.MachineAugmentControl;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.heat.HeatAPI;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.capabilities.heat.BasicHeatCapacitor;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.lib.multiblock.IMultiblock;
import mekanism.common.lib.multiblock.MultiblockCache;
import mekanism.common.lib.multiblock.MultiblockData;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.prefab.TileEntityMultiblock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpypowerqa")
@PrefixGameTestTemplate(false)
public final class MultiblockGeneratorTest {
    @GameTest(template = "power", batch = "sharedGenerators", timeoutTicks = 220)
    public static void formedPowerStructuresShareOneSetOfPartsAndRetainTheirNativeCache(GameTestHelper test) throws ReflectiveOperationException {
        var fixtures = new ArrayList<Fixture>();
        for (var family : Family.values()) {
            if (ModList.get().isLoaded(family.mod)) {
                var start = test.absolutePos(new BlockPos(1, 3 + 24 * fixtures.size(), 1));
                fixtures.add(build(test, family, start));
            }
        }
        var saved = new ArrayList<Snapshot>();
        test.startSequence()
                .thenWaitUntil(() -> fixtures.forEach(fixture -> assertFormed(test, fixture)))
                .thenExecute(() -> fixtures.forEach(fixture -> saved.add(fitAndReform(test, fixture))))
                .thenWaitUntil(() -> {
                    for (var snapshot : saved) {
                        assertFormed(test, snapshot.fixture);
                        test.assertTrue(!snapshot.originalId.equals(snapshot.fixture.machine.getMultiblock().inventoryID),
                                "The native cache must have been rebound after a real shell change");
                    }
                })
                .thenExecute(() -> saved.forEach(snapshot -> verifyReadback(test, snapshot)))
                .thenSucceed();
    }

    private static Fixture build(GameTestHelper test, Family family, BlockPos start) throws ReflectiveOperationException {
        Class<?> builderType = Class.forName(family.builder);
        var build = builderType.getDeclaredMethod("build", Level.class, BlockPos.class, boolean.class);
        build.setAccessible(true);
        var level = test.getLevel();
        build.invoke(builderType.getConstructor().newInstance(), level, start, false);
        var peerPos = start.offset(family.peerPos);
        var port = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(family.mod + ':' + family.port)).orElseThrow();
        level.setBlockAndUpdate(peerPos, port.defaultBlockState());
        var machine = (TileEntityMultiblock<?>) level.getBlockEntity(start.offset(family.machinePos));
        var peer = (TileEntityMultiblock<?>) level.getBlockEntity(peerPos);
        test.assertTrue(machine != null && peer != null, "Build the native structure and its port " + family);
        return new Fixture(family, machine, peer, start.offset(family.shellPos));
    }

    private static void assertFormed(GameTestHelper test, Fixture fixture) {
        var data = fixture.machine.getMultiblock();
        test.assertTrue(data.isFormed() && data.inventoryID != null && data == fixture.peer.getMultiblock()
                        && data.inventoryID.equals(fixture.machine.getCacheID()) && data.inventoryID.equals(fixture.peer.getCacheID()),
                "Both native block entities must see the same formed structure " + fixture.family);
    }

    private static Snapshot fitAndReform(GameTestHelper test, Fixture fixture) {
        var machine = fixture.machine;
        var peer = fixture.peer;
        var data = machine.getMultiblock();
        var water = data.getFluidTanks(null).getFirst();
        var energy = data.getEnergyContainers(null).stream().findFirst().orElse(null);
        var chemical = data.getChemicalTanks(null);
        // Use the same operating injection rate on each native reactor when measuring its water and steam tanks.
        if (fixture.family.heated) {
            invoke(data, "setInjectionRate", int.class, 4);
        }
        int baseWater = water.getCapacity();
        long baseEnergy = energy == null ? 0 : energy.getMaxEnergy();
        var baseChemical = chemical.stream().map(IChemicalTank::getCapacity).toList();
        long before = fixture.family.heated ? sampleHeat(test, data, energy) : 0;

        installAtPanel(test, machine);
        test.assertTrue(MachineUpgrades.component(peer).is(EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.get()),
                "Installation from the native panel must be visible at the port " + fixture.family);
        test.assertTrue(MultiblockGeneratorSupport.ruleHost(machine) == MultiblockGeneratorSupport.ruleHost(peer),
                "A data-pack rule must use the same machine type at the panel and port");
        AddonPowerTest.augment(test, peer, 0, EnthalpyItems.FLUID_CAPACITY_AUGMENT.toStack());
        if (fixture.family != Family.TURBINE) {
            AddonPowerTest.augment(test, machine, 1, EnthalpyItems.CHEMICAL_CAPACITY_AUGMENT.toStack());
        }
        if (fixture.family.heated) {
            AddonPowerTest.augment(test, peer, 2, EnthalpyItems.GENERATOR_EFFICIENCY_AUGMENT.toStack());
            long after = sampleHeat(test, data, energy);
            test.assertTrue(before > 0 && after == before + before / 4,
                    "Only apply the bonus to native casing heat on " + fixture.family + " " + before + " -> " + after);
            LogUtils.getLogger().info("MKE_MULTIBLOCK_FUSION_HEAT {} {} -> {} FE", fixture.family, before, after);
        }
        var stats = MachineUpgrades.stats(machine);
        test.assertTrue(baseWater > 0 && water.getCapacity() > baseWater && water.getCapacity() == stats.processingFluidCapacity(baseWater),
                "Expand the original shared water buffer " + fixture.family);
        if (energy != null) {
            test.assertTrue(energy.getMaxEnergy() == stats.energyCapacity(baseEnergy) && energy.getMaxEnergy() > baseEnergy
                            && energy.insert(1, Action.SIMULATE, AutomationType.EXTERNAL) == 1,
                    "Expand the existing output-only energy buffer " + fixture.family);
            test.assertTrue(new MachineUpgrades.AugmentCatalogue(machine).entries().stream()
                            .noneMatch(record -> record.item().equals(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.getId())),
                    "Ejection already uses the native whole-buffer limit");
        }
        for (int index = 0; index < chemical.size(); index++) {
            long base = baseChemical.get(index);
            long expected = fixture.family.expandsChemical(index) ? stats.processingChemicalCapacity(base) : base;
            test.assertTrue(chemical.get(index).getCapacity() == expected,
                    "Keep the original fuel and waste capacities while expanding the working tank " + fixture.family + " tank " + index);
        }
        if (fixture.family == Family.TURBINE) {
            verifyTurbineCycle(test, data, energy);
            chemical.getFirst().setEmpty();
        }
        if (fixture.family.heated) {
            double ambient = HeatAPI.getAmbientTemp(test.getLevel(), machine.getBlockPos());
            invoke(data, "setPlasmaTemp", double.class, ambient);
            var casing = (BasicHeatCapacitor) data.getHeatCapacitors(null).getFirst();
            casing.setHeat(casing.getHeatCapacity() * ambient);
            refreshTemperatures(data);
        }
        if (fixture.family == Family.FISSION) {
            test.assertTrue(MachineAugmentPreview.capture(machine).mode() == MachineAugmentPreview.Mode.REACTOR_COOLANT,
                    "The fission panel reports its two coolant capacities");
        }
        if (energy != null) {
            energy.setEnergy(baseEnergy + 17);
        }
        water.setStack(new FluidStack(Fluids.WATER, baseWater + 13));
        test.assertTrue(MachineUpgrades.removeComponent(peer).isEmpty(),
                "Protect the native cache when taking the component would overfill a tank");
        var drop = machine.getBlockState().getBlock().asItem().getDefaultInstance();
        MekanismMachineSupport.saveToDrop(machine, drop);
        test.assertTrue(!MachineUpgrades.hasCarriedParts(drop), "A casing item must not copy shared upgrades");
        var originalId = data.inventoryID;
        roundTripCache(machine, test);
        var level = test.getLevel();
        var shell = level.getBlockState(fixture.shell);
        level.setBlockAndUpdate(fixture.shell, Blocks.AIR.defaultBlockState());
        test.assertTrue(!machine.getMultiblock().isFormed() && MachineUpgrades.component(machine).isEmpty(),
                "Idle casings cannot access the stored components");
        level.setBlockAndUpdate(fixture.shell, shell);
        return new Snapshot(fixture, originalId, baseEnergy, baseWater);
    }

    private static void installAtPanel(GameTestHelper test, TileEntityMultiblock<?> machine) {
        var player = test.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var provider = Attribute.getOrThrow(machine.getBlockHolder(), AttributeGui.class).getProvider(machine, true);
        var menu = (MekanismTileContainer<?>) provider.createMenu(1, player.getInventory(), player);
        try {
            test.assertTrue(((MachineAugmentControl.MenuView) menu).mekenthalpy$parts() != null, "The existing native menu exposes a component page");
            var component = EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.toStack();
            test.assertTrue(MachineUpgrades.installMachinePart(machine, component, -1) == MachineUpgrades.InstallResult.INSTALLED
                            && component.isEmpty(),
                    "The panel's server rules consume exactly one integral component");
        } finally {
            menu.removed(player);
        }
    }

    private static <DATA extends MultiblockData> void roundTripCache(IMultiblock<DATA> tile, GameTestHelper test) {
        DATA data = tile.getMultiblock();
        var manager = tile.getManager();
        var registries = test.getLevel().registryAccess();
        data.markDirty();
        manager.handleDirtyMultiblock(data);
        var serialized = new CompoundTag();
        manager.getCache(data.inventoryID).save(registries, serialized);
        var restored = manager.createCache();
        restored.load(registries, serialized);
        var duplicate = manager.createCache();
        duplicate.load(registries, serialized);
        var rejected = new MultiblockCache.RejectContents();
        var merge = manager.createCache();
        merge.load(registries, serialized);
        merge.merge(duplicate, rejected);
        test.assertTrue(rejected.rejectedItems.stream().filter(stack -> stack.is(EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.get())).count() == 1
                        && rejected.rejectedItems.stream().filter(stack -> stack.is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())).count() == 1,
                "A cache merge returns each conflicting part exactly once through Mekanism");
        manager.trackCache(data.inventoryID, restored);
    }

    private static void verifyReadback(GameTestHelper test, Snapshot snapshot) {
        var fixture = snapshot.fixture;
        var machine = fixture.machine;
        var data = machine.getMultiblock();
        var water = data.getFluidTanks(null).getFirst();
        var energy = data.getEnergyContainers(null).stream().findFirst().orElse(null);
        test.assertTrue(MachineUpgrades.component(machine).is(EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.get())
                        && MachineUpgrades.augment(fixture.peer, 0).is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())
                        && water.getFluidAmount() == snapshot.water + 13
                        && (energy == null || energy.getEnergy() == snapshot.energy + 17),
                "Re-form with saved parts, water and FE " + fixture.family);
        water.setEmpty();
        if (energy != null) energy.setEnergy(0);
        test.assertTrue(MachineUpgrades.removeAugment(fixture.peer, 0).is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())
                        && MachineUpgrades.removeComponent(machine).is(EnthalpyItems.RESONANT_INTEGRAL_COMPONENT.get())
                        && MachineUpgrades.removeComponent(fixture.peer).isEmpty(),
                "The connected panels can only withdraw each part once " + fixture.family);
        LogUtils.getLogger().info("MKE_SHARED_MULTIBLOCK_OK {} native_FE={} native_water={}",
                fixture.family, snapshot.energy, snapshot.water);
    }

    private static long sampleHeat(GameTestHelper test, MultiblockData data, IEnergyContainer energy) {
        energy.setEnergy(0);
        var heat = (BasicHeatCapacitor) data.getHeatCapacitors(null).getFirst();
        heat.setHeat(heat.getHeatCapacity() * 12_000);
        refreshTemperatures(data);
        data.tick(test.getLevel());
        return energy.getEnergy();
    }

    private static void refreshTemperatures(MultiblockData data) {
        try {
            var refresh = data.getClass().getDeclaredMethod("updateTemperatures");
            refresh.setAccessible(true);
            refresh.invoke(data);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot prime the native heat snapshot on " + data.getClass(), e);
        }
    }

    private static void verifyTurbineCycle(GameTestHelper test, MultiblockData data, IEnergyContainer energy) {
        var steam = data.getChemicalTanks(null).getFirst();
        steam.setStack(MekanismChemicals.STEAM.asStack(1_000_000));
        data.tick(test.getLevel());
        int water = data.getFluidTanks(null).getFirst().getFluidAmount();
        long used = 1_000_000 - steam.getStored();
        test.assertTrue(energy.getEnergy() > 0 && used > 0 && water == used,
                "The real turbine cycle turns the native steam debit into power and condensate");
        energy.setEnergy(energy.getMaxEnergy());
        long before = steam.getStored();
        data.tick(test.getLevel());
        test.assertTrue(steam.getStored() == before, "A full shared buffer pauses steam consumption");
    }

    private static void invoke(MultiblockData data, String method, Class<?> parameter, Object value) {
        try {
            data.getClass().getMethod(method, parameter).invoke(data, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot configure the native reactor on " + data.getClass(), e);
        }
    }

    private record Fixture(Family family, TileEntityMultiblock<?> machine, TileEntityMultiblock<?> peer, BlockPos shell) {
    }

    private record Snapshot(Fixture fixture, UUID originalId, long energy, int water) {
    }

    private enum Family {
        TURBINE("mekanismgenerators", "mekanism.generators.common.registries.GeneratorsBuilders$TurbineBuilder", "turbine_valve",
                new BlockPos(0, 0, 0), new BlockPos(8, 2, 0), new BlockPos(0, 0, 1), false),
        FISSION("mekanismgenerators", "mekanism.generators.common.registries.GeneratorsBuilders$FissionReactorBuilder", "fission_reactor_port",
                new BlockPos(0, 0, 0), new BlockPos(8, 2, 0), new BlockPos(0, 0, 1), false),
        FUSION("mekanismgenerators", "mekanism.generators.common.registries.GeneratorsBuilders$FusionReactorBuilder", "fusion_reactor_port",
                new BlockPos(2, 4, 2), new BlockPos(2, 1, 0), new BlockPos(2, 2, 0), true),
        NAQUADAH("mekanism_extras", "com.jerry.mekextras.common.command.builders.ExtraBuilders$NaquadahReactorBuilder", "naquadah_reactor_port",
                new BlockPos(4, 8, 4), new BlockPos(4, 3, 0), new BlockPos(4, 4, 0), true),
        BETTER_FUSION("bfr", "igentuman.bfr.common.registries.BfrBuilders$FusionReactorBuilder", "fusion_reactor_port",
                new BlockPos(2, 4, 2), new BlockPos(2, 1, 0), new BlockPos(2, 2, 0), true);

        private final String mod;
        private final String builder;
        private final String port;
        private final BlockPos machinePos;
        private final BlockPos peerPos;
        private final BlockPos shellPos;
        private final boolean heated;

        Family(String mod, String builder, String port, BlockPos machinePos, BlockPos peerPos, BlockPos shellPos, boolean heated) {
            this.mod = mod;
            this.builder = builder;
            this.port = port;
            this.machinePos = machinePos;
            this.peerPos = peerPos;
            this.shellPos = shellPos;
            this.heated = heated;
        }

        private boolean expandsChemical(int index) {
            return this == FISSION ? index == 1 || index == 3 : heated && index == 3;
        }
    }
}
