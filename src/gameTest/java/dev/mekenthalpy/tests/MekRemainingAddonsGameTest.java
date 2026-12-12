package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost.CompactFusionCoolant;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.config.value.CachedIntValue;
import mekanism.common.registries.MekanismGases;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekRemainingAddonsGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void correspondingForgeMagicAndCompactMachinesKeepTheirNativeBuffers(GameTestHelper test)
            throws ReflectiveOperationException {
        if (ModList.get().isLoaded("mekanism_magic") && ModList.get().isLoaded("occultism")) {
            var machines = List.of("dimension_miner", "mini_ritual_assembler", "ritual_engine", "spirit_processor");
            for (String path : machines) {
                test.assertTrue(ForgeRegistries.BLOCKS.containsKey(id("mekanism_magic", path)), "Missing Magic machine " + path);
                checkEnergy(test, "mekanism_magic", path);
            }
            var factories = ForgeRegistries.BLOCKS.getKeys().stream()
                    .filter(key -> key.getNamespace().equals("mekanism_magic") && key.getPath().endsWith("_spirit_factory"))
                    .map(ResourceLocation::getPath).sorted().toList();
            int expected = ModList.get().isLoaded("mekanism_extras") ? 8 : 4;
            test.assertTrue(factories.size() == expected, "Expected " + expected + " registered spirit factories");
            for (String path : factories) {
                checkEnergy(test, "mekanism_magic", path);
            }
            System.out.println("MKE_REMAINING_MAGIC_OK checked=" + (machines.size() + factories.size())
                    + " machines=" + machines.size() + " factories=" + factories.size());
        }
        if (ModList.get().isLoaded("compactmekanismmachines")) {
            verifyCompactTurbineCondensate(test);
            checkEnergy(test, "compactmekanismmachines", "compressed_wind_generator_x8");
            verifyCompactCoolant(test);
            System.out.println("MKE_REMAINING_COMPACT_OK turbine, compressed wind and coolant");
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void compactFusionKeepsElectricAndCoolingExpansionSeparate(GameTestHelper test) {
        if (!ModList.get().isLoaded("compactmekanismmachinesplus")) {
            test.succeed();
            return;
        }
        var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS,
                id("compactmekanismmachinesplus", "compact_fusion_reactor"));
        var coolant = (CompactFusionCoolant) tile;
        var energy = tile.getEnergyContainers(null).get(0);
        var water = coolant.mekenthalpy$water();
        var steam = coolant.mekenthalpy$steam();
        var energyBase = energy.getMaxEnergy().copy();
        int waterBase = water.getCapacity();
        long steamBase = steam.getCapacity();
        var fuel = tile.getGasTanks(null).stream().filter(tank -> tank != steam).toList();
        var fuelCapacities = fuel.stream().map(IGasTank::getCapacity).toList();
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.slots() == 2, "Expose both Thermal part sockets on compact fusion");
        test.assertTrue(parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT)),
                "Install the native hardened component");
        int waterExpanded = (int) Math.min(Integer.MAX_VALUE, 2L * waterBase);
        long steamExpanded = (long) Math.min(Long.MAX_VALUE, 2D * steamBase);
        test.assertTrue(energy.getMaxEnergy().equals(energyBase.multiply(2)) && water.getCapacity() == waterExpanded
                        && steam.getCapacity() == steamExpanded,
                "The component expands the native energy, water and steam containers");
        test.assertTrue(parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL)),
                "Install the native storage coil");
        test.assertTrue(energy.getMaxEnergy().equals(energyBase.multiply(12)) && water.getCapacity() == waterExpanded
                        && steam.getCapacity() == steamExpanded && fuel.stream().map(IGasTank::getCapacity).toList().equals(fuelCapacities),
                "The coil only expands energy and fuel tanks retain their capacities");

        var storedEnergy = energyBase.multiply(3);
        int waterAmount = waterExpanded > waterBase ? waterBase + 1 : waterBase;
        long steamAmount = steamExpanded > steamBase ? steamBase + 1 : steamBase;
        energy.setEnergy(storedEnergy);
        water.setStackUnchecked(new FluidStack(Fluids.WATER, waterAmount));
        steam.setStackUnchecked(MekanismGases.STEAM.getStack(steamAmount));
        var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
        test.getLevel().setBlockEntity(restored);
        var restoredParts = MachineParts.get(restored);
        var restoredEnergy = restored.getEnergyContainers(null).get(0);
        var restoredCoolant = (CompactFusionCoolant) restored;
        test.assertTrue(restoredParts != null && restoredParts.storageMultiplier() == 12D
                        && restoredEnergy.getEnergy().equals(storedEnergy) && restoredEnergy.getMaxEnergy().equals(energyBase.multiply(12))
                        && restoredCoolant.mekenthalpy$water().getFluidAmount() == waterAmount
                        && restoredCoolant.mekenthalpy$water().getCapacity() == waterExpanded
                        && restoredCoolant.mekenthalpy$steam().getStored() == steamAmount
                        && restoredCoolant.mekenthalpy$steam().getCapacity() == steamExpanded,
                "Region readback retains components and contents above native capacities");
        test.assertTrue(restoredParts.remove(1).isEmpty(), "Above-limit energy prevents taking out the coil");
        restoredEnergy.setEnergy(energyBase);
        test.assertTrue(!restoredParts.remove(1).isEmpty() && restoredCoolant.mekenthalpy$steam().getCapacity() == steamExpanded,
                "Taking out the coil keeps component-provided cooling capacity");
        if (waterExpanded > waterBase || steamExpanded > steamBase) {
            test.assertTrue(restoredParts.remove(0).isEmpty(), "Above-native coolant prevents taking out the component");
        }
        restoredCoolant.mekenthalpy$water().setStackUnchecked(new FluidStack(Fluids.WATER, waterBase));
        restoredCoolant.mekenthalpy$steam().setStackUnchecked(MekanismGases.STEAM.getStack(steamBase));
        test.assertTrue(!restoredParts.remove(0).isEmpty()
                        && restoredCoolant.mekenthalpy$water().getFluidAmount() == waterBase
                        && restoredCoolant.mekenthalpy$steam().getStored() == steamBase,
                "Removal at the native limits preserves the contents");
        System.out.println("MKE_COMPACT_PLUS_FUSION_OK native energy, coolant, fuel, removal and region readback");
        test.succeed();
    }

    private static void checkEnergy(GameTestHelper test, String namespace, String name) {
        var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, id(namespace, name));
        var energy = tile.getEnergyContainers(null).get(0);
        var base = energy.getMaxEnergy().copy();
        var parts = MachineParts.get(tile);
        test.assertTrue(parts != null && parts.slots() == 2, "Attach the component sockets to " + name);
        test.assertTrue(parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                && parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL)),
                "Install official Thermal parts in " + name);
        test.assertTrue(energy.getMaxEnergy().equals(base.multiply(12)), "Expand the add-on's original energy container " + name);
        energy.setEnergy(base.multiply(3));
        var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
        test.getLevel().setBlockEntity(restored);
        var readback = restored.getEnergyContainers(null).get(0);
        test.assertTrue(readback.getEnergy().equals(base.multiply(3)) && readback.getMaxEnergy().equals(base.multiply(12))
                        && MekThermalPart.forStack(MachineParts.get(restored).copyAt(0)) == MekThermalPart.HARDENED,
                "Region readback must keep parts, energy and capacity on " + name);
        System.out.println("MKE_REMAINING_BUFFER_OK " + namespace + ":" + name);
    }

    private static void verifyCompactTurbineCondensate(GameTestHelper test) throws ReflectiveOperationException {
        var configClass = Class.forName("com.CompactMekanismMachines.common.config.CompactMekanismMachinesConfig");
        var machines = configClass.getField("machines").get(null);
        var capacity = (CachedIntValue) machines.getClass().getField("turbinefluidcapacity").get(machines);
        int original = capacity.get();
        var turbineId = id("compactmekanismmachines", "compact_industrial_turbine");
        try {
            int nativeCapacity = 1_000_000;
            capacity.set(nativeCapacity);
            var tile = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, turbineId);
            var water = tile.getFluidTanks(null).get(0);
            var energy = tile.getEnergyContainers(null).get(0);
            var baseEnergy = energy.getMaxEnergy().copy();
            long steamCapacity = tile.getGasTanks(null).get(0).getCapacity();
            var parts = MachineParts.get(tile);
            test.assertTrue(water.getCapacity() == nativeCapacity
                            && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT)),
                    "Install a component on a turbine with a finite condensate capacity");
            test.assertTrue(parts.install(1, CrossSmelterGameTest.part(ThermalEndpoints.STORAGE_COIL))
                            && water.getCapacity() == nativeCapacity * 2 && energy.getMaxEnergy().equals(baseEnergy.multiply(12))
                            && tile.getGasTanks(null).get(0).getCapacity() == steamCapacity,
                    "The component doubles condensate capacity and the coil expands energy");
            int stored = nativeCapacity + 1;
            energy.setEnergy(baseEnergy.multiply(3));
            test.assertTrue(water.insert(new FluidStack(Fluids.WATER, stored), Action.EXECUTE, AutomationType.INTERNAL).isEmpty(),
                    "The original turbine tank accepts the expanded condensate stock");
            var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, tile);
            test.getLevel().setBlockEntity(restored);
            var restoredWater = restored.getFluidTanks(null).get(0);
            var restoredEnergy = restored.getEnergyContainers(null).get(0);
            var restoredParts = MachineParts.get(restored);
            test.assertTrue(restoredWater.getFluidAmount() == stored && restoredWater.getCapacity() == nativeCapacity * 2
                            && restoredEnergy.getEnergy().equals(baseEnergy.multiply(3)),
                    "Keep energy and expanded condensate across a region read");
            restoredEnergy.setEnergy(baseEnergy);
            test.assertTrue(!restoredParts.remove(1).isEmpty() && restoredParts.remove(0).isEmpty(),
                    "Only removing the hardened component requires draining excess condensate");
            restoredWater.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
            test.assertTrue(!restoredParts.remove(0).isEmpty() && restoredWater.getFluidAmount() == nativeCapacity,
                    "Keep the water when removing the component at native capacity");

            capacity.set(Integer.MAX_VALUE);
            test.assertTrue(restoredParts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT))
                            && restoredWater.getCapacity() == Integer.MAX_VALUE,
                    "Use the native integer limit without overflowing");
            restoredWater.setStack(new FluidStack(Fluids.WATER, Integer.MAX_VALUE));
            test.assertTrue(!restoredParts.remove(0).isEmpty() && restoredWater.getFluidAmount() == Integer.MAX_VALUE,
                    "The full native limit is safe to retain when removing the component");
            System.out.println("MKE_COMPACT_TURBINE_CONDENSATE_OK finite, saturated and region reload");
        } finally {
            capacity.set(original);
        }
    }

    private static void verifyCompactCoolant(GameTestHelper test) throws ReflectiveOperationException {
        var reactor = (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, id("compactmekanismmachines", "compact_fission_reactor"));
        var parts = MachineParts.get(reactor);
        var water = (IExtendedFluidTank) reactor.getClass().getField("coolantFluidTank").get(reactor);
        var chilled = (IGasTank) reactor.getClass().getField("coolantGasTank").get(reactor);
        var hot = (IGasTank) reactor.getClass().getField("heatedCoolantTank").get(reactor);
        var fuel = (IGasTank) reactor.getClass().getField("fuelTank").get(reactor);
        var waste = (IGasTank) reactor.getClass().getField("wasteTank").get(reactor);
        int waterBase = water.getCapacity();
        long chilledBase = chilled.getCapacity();
        long hotBase = hot.getCapacity();
        long fuelBase = fuel.getCapacity();
        long wasteBase = waste.getCapacity();
        test.assertTrue(parts != null && parts.slots() == 1 && parts.install(0, CrossSmelterGameTest.part(ThermalEndpoints.HARDENED_COMPONENT)),
                "Install a hardened component on the compact reactor");
        int expandedWater = (int) Math.min(Integer.MAX_VALUE, 2L * waterBase);
        test.assertTrue(water.getCapacity() == expandedWater && chilled.getCapacity() == chilledBase * 2
                        && hot.getCapacity() == hotBase * 2 && fuel.getCapacity() == fuelBase && waste.getCapacity() == wasteBase,
                "Expect capped water capacity and double coolant gas and steam capacities. Got water " + water.getCapacity()
                        + ", cold coolant " + chilled.getCapacity() + ", heat coolant " + hot.getCapacity());
        if (expandedWater > waterBase) {
            water.setStack(new FluidStack(Fluids.WATER, waterBase + 1));
            test.assertTrue(water.getFluidAmount() == waterBase + 1 && parts.remove(0).isEmpty(),
                    "Water over native capacity blocks removal");
        }
        water.setStack(new FluidStack(Fluids.WATER, waterBase));
        hot.setStackUnchecked(MekanismGases.STEAM.getStack(hotBase + 1));
        test.assertTrue(parts.remove(0).isEmpty(), "Heated coolant over native capacity blocks removal");
        hot.setStackUnchecked(mekanism.api.chemical.gas.GasStack.EMPTY);
        test.assertTrue(!parts.remove(0).isEmpty() && water.getCapacity() == waterBase && water.getFluidAmount() == waterBase,
                "Removal at the old water limit preserves the entire tank, including when its limit is already the integer maximum");
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }
}

