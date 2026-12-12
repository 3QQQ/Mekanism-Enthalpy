package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismGases;
import mekanism.common.registries.MekanismInfuseTypes;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekNativeBufferGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void fourChemicalProcessesExpandAcrossAllFactoryTiers(GameTestHelper test) {
        for (String prefix : List.of("", "basic_", "advanced_", "elite_", "ultimate_")) {
            checkGas(test, device(prefix, "osmium_compressor", "compressing_factory"), MekanismGases.OSMIUM.getStack(1));
            checkGas(test, device(prefix, "purification_chamber", "purifying_factory"), MekanismGases.OXYGEN.getStack(1));
            checkGas(test, device(prefix, "chemical_injection_chamber", "injecting_factory"), MekanismGases.HYDROGEN_CHLORIDE.getStack(1));
            var infuser = place(test, device(prefix, "metallurgic_infuser", "infusing_factory"));
            var tanks = infuser.getInfusionTanks(null);
            test.assertTrue(tanks.size() == 1 && infuser.getGasTanks(null).isEmpty(), "Use one original shared infusion tank");
            verifyChemical(test, infuser, tanks.get(0), MekanismInfuseTypes.CARBON.getStack(1));
        }
        System.out.println("MKE_NATIVE_CHEMICAL_TANKS_OK 4 processors and 16 factories");
        test.succeed();
    }

    private static String device(String prefix, String single, String factory) {
        return "mekanism:" + (prefix.isEmpty() ? single : prefix + factory);
    }

    private static void checkGas(GameTestHelper test, String name, mekanism.api.chemical.gas.GasStack sample) {
        var machine = place(test, name);
        var tanks = machine.getGasTanks(null);
        test.assertTrue(tanks.size() == 1, "Use the original shared process gas tank on " + name);
        var tank = tanks.get(0);
        test.assertTrue(!tank.insert(MekanismGases.HYDROGEN.getStack(1), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                && tank.isEmpty(), "The original gas filter rejects unrelated gases on " + name);
        verifyChemical(test, machine, tank, sample);
    }

    private static <C extends Chemical<C>, S extends ChemicalStack<C>> void verifyChemical(
            GameTestHelper test, TileEntityMekanism machine, IChemicalTank<C, S> tank, S content) {
        long original = tank.getCapacity();
        var parts = MekComponentHostGameTest.install(test, machine, true);
        test.assertTrue(tank.getCapacity() == original * 2, "The component doubles only the original tank on " + machine.getBlockState());
        content.setAmount(original + 1);
        test.assertTrue(tank.insert(content, Action.SIMULATE, AutomationType.EXTERNAL).isEmpty() && tank.isEmpty()
                        && tank.insert(content, Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                        && tank.getStored() == original + 1, "Accept the supported chemical without mutating during simulation");
        test.assertTrue(!parts.remove(1).isEmpty() && tank.getCapacity() == original * 2 && parts.remove(0).isEmpty(),
                "An over-capacity chemical only prevents component removal");
        test.assertTrue(tank.extract(1, Action.SIMULATE, AutomationType.INTERNAL).getAmount() == 1
                        && tank.getStored() == original + 1, "Simulate the normal machine debit without consuming stock");
        tank.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
        test.assertTrue(!parts.remove(0).isEmpty() && tank.getStored() == original && tank.getCapacity() == original,
                "Retain the original stock on removal");
    }

    @GameTest(template = "empty", timeoutTicks = 180)
    public static void infusionTransfersThroughPressurizedTubeAndSurvivesUpgrade(GameTestHelper test) {
        var infuser = (TileEntityMetallurgicInfuser) CrossSmelterGameTest.place(test, POS.east(2), ResourceLocation.parse("mekanism:metallurgic_infuser"));
        var source = (TileEntityChemicalTank) place(test, "mekanism:basic_chemical_tank");
        source.setFacing(Direction.EAST);
        infuser.getConfig().getConfig(TransmissionType.INFUSION).fill(DataType.INPUT);
        var original = infuser.infusionTank.getCapacity();
        MekComponentHostGameTest.install(test, infuser, true);
        var tube = ForgeRegistries.BLOCKS.getValue(ResourceLocation.parse("mekanism:basic_pressurized_tube"));
        test.setBlock(POS.east(), tube);
        source.getInfusionTank().setStack(MekanismInfuseTypes.REDSTONE.getStack(original * 2));
        test.startSequence()
                .thenWaitUntil(() -> test.assertTrue(infuser.infusionTank.getStored() == original * 2 && source.getInfusionTank().isEmpty(),
                        "Move the entire double capacity through the native pressurized tube"))
                .thenExecute(() -> {
                    var factory = MekAddonComponentHostGameTest.upgrade(test, infuser, "mekanism", "basic_tier_installer", "basic_infusing_factory");
                    var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, factory);
                    var tank = restored.getInfusionTanks(null).get(0);
                    test.assertTrue(tank.getStored() == original * 2 && tank.getType() == MekanismInfuseTypes.REDSTONE.getChemical()
                                    && MachineParts.get(restored).storageMultiplier() == 12,
                            "Retain the infusion stock and both Thermal parts when upgrading and saving");
                    System.out.println("MKE_NATIVE_INFUSION_PIPE_OK " + tank.getStored() + " redstone carried into the factory");
                }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void liquidFuelGeneratorsKeepTheirConsumptionAndFilters(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekanismgenerators")) {
            test.succeed();
            return;
        }
        var bioethanol = ForgeRegistries.FLUIDS.getValue(ResourceLocation.parse("mekanismgenerators:bioethanol"));
        var heat = generators(test, POS, "heat_generator", Fluids.LAVA);
        var bio = generators(test, POS.east(2), "bio_generator", bioethanol);
        test.runAfterDelay(8, () -> {
            for (var pair : List.of(heat, bio)) {
                var plain = pair.get(0).getFluidTanks(null).get(0);
                var fitted = pair.get(1).getFluidTanks(null).get(0);
                int used = plain.getCapacity() - plain.getFluidAmount();
                test.assertTrue(used > 0 && fitted.getCapacity() - fitted.getFluidAmount() == used,
                        "The original generator charges the same amount of fluid per tick");
                var restored = (TileEntityMekanism) CrossSmelterGameTest.readRegion(test, pair.get(1));
                var saved = restored.getFluidTanks(null).get(0);
                var parts = MachineParts.get(restored);
                test.assertTrue(saved.getFluid().isFluidEqual(fitted.getFluid()) && saved.getFluidAmount() == fitted.getFluidAmount()
                                && !parts.remove(1).isEmpty() && parts.remove(0).isEmpty(),
                        "Restored excess fuel blocks only removal of the component");
                saved.extract(saved.getFluidAmount() - plain.getCapacity(), Action.EXECUTE, AutomationType.INTERNAL);
                test.assertTrue(!parts.remove(0).isEmpty() && saved.getFluidAmount() == plain.getCapacity(), "Drain and retain the native capacity");
                System.out.println("MKE_NATIVE_FUEL_TANK_OK " + pair.get(0).getBlockState().getBlock() + " used=" + used);
            }
            test.succeed();
        });
    }

    private static List<TileEntityMekanism> generators(GameTestHelper test, BlockPos pos, String name, Fluid fuel) {
        var id = ResourceLocation.fromNamespaceAndPath("mekanismgenerators", name);
        var plain = (TileEntityMekanism) CrossSmelterGameTest.place(test, pos, id);
        var fitted = (TileEntityMekanism) CrossSmelterGameTest.place(test, pos.south(2), id);
        MekComponentHostGameTest.install(test, fitted, true);
        var pair = List.of(plain, fitted);
        test.assertTrue(fitted.getFluidTanks(null).get(0).getCapacity() == plain.getFluidTanks(null).get(0).getCapacity() * 2,
                "Expand the generator's fuel tank using only the hardened component");
        for (var generator : pair) {
            var tank = generator.getFluidTanks(null).get(0);
            test.assertTrue(!tank.insert(new FluidStack(Fluids.WATER, 1), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty()
                            && tank.insert(new FluidStack(fuel, tank.getCapacity()), Action.EXECUTE, AutomationType.EXTERNAL).isEmpty(),
                    "The original generator still accepts only its own fuel");
        }
        return pair;
    }

    private static TileEntityMekanism place(GameTestHelper test, String name) {
        test.setBlock(POS, Blocks.AIR);
        return (TileEntityMekanism) CrossSmelterGameTest.place(test, POS, ResourceLocation.parse(name));
    }
}
