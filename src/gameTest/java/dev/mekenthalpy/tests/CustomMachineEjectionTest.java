package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.RelativeSide;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.interfaces.ISideConfiguration;
import mekanism.common.tile.prefab.TileEntityConfigurableMachine;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyaddonqa")
@PrefixGameTestTemplate(false)
public final class CustomMachineEjectionTest {
    @GameTest(template = "phase2", batch = "custom_machine_ejection", timeoutTicks = 160)
    public static void convertersKeepFeedAndEjectPaidProducts(GameTestHelper test) {
        if (!ModList.get().isLoaded("mekanismcustommachines")) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 2, 1)).above(5);
        var chemical = place(level, pos, "chemical");
        var fluid = place(level, pos.above(4), "fluid");
        var chemicalPort = RelativeSide.RIGHT.getDirection(chemical.getDirection());
        var fluidPort = RelativeSide.RIGHT.getDirection(fluid.getDirection());
        var chemDestPos = pos.relative(chemicalPort);
        var fluidDestPos = fluid.getBlockPos().relative(fluidPort);
        level.setBlockAndUpdate(chemDestPos, MekanismBlocks.BASIC_CHEMICAL_TANK.get().defaultBlockState());
        level.setBlockAndUpdate(fluidDestPos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var chemReceiver = (TileEntityChemicalTank) level.getBlockEntity(chemDestPos);
        side(chemReceiver, TransmissionType.CHEMICAL, RelativeSide.fromDirections(chemReceiver.getDirection(), chemicalPort.getOpposite()), DataType.INPUT);
        chemReceiver.getConfig().getConfig(TransmissionType.CHEMICAL).setEjecting(false);
        var gasSink = chemReceiver.getChemicalTanks(null).getFirst();
        var fluidSink = ((TileEntityFluidTank) level.getBlockEntity(fluidDestPos)).fluidTank;

        side(chemical, TransmissionType.CHEMICAL, RelativeSide.LEFT, DataType.INPUT);
        side(fluid, TransmissionType.FLUID, RelativeSide.LEFT, DataType.INPUT);
        side(chemical, TransmissionType.CHEMICAL, RelativeSide.RIGHT, DataType.INPUT_OUTPUT);
        side(fluid, TransmissionType.FLUID, RelativeSide.RIGHT, DataType.INPUT_OUTPUT);
        var chemConfig = chemical.getConfig().getConfig(TransmissionType.CHEMICAL);
        var fluidConfig = fluid.getConfig().getConfig(TransmissionType.FLUID);
        chemConfig.setEjecting(true);
        fluidConfig.setEjecting(true);

        for (var inlet : List.of(RelativeSide.LEFT, RelativeSide.RIGHT)) {
            var gasFeed = level.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.block(), pos, inlet.getDirection(chemical.getDirection()));
            var waterFeed = level.getCapability(Capabilities.FluidHandler.BLOCK, fluid.getBlockPos(), inlet.getDirection(fluid.getDirection()));
            test.assertTrue(gasFeed != null && gasFeed.insertChemical(MekanismChemicals.OXYGEN.asStack(10), Action.EXECUTE).isEmpty(), "Oxygen inlet " + inlet);
            test.assertTrue(waterFeed != null && waterFeed.fill(new FluidStack(Fluids.WATER, 100), FluidAction.EXECUTE) == 100, "Water inlet " + inlet);
        }
        var gases = chemical.getChemicalTanks(null);
        var liquids = fluid.getFluidTanks(null);
        var gasEnergy = (MachineEnergyContainer<?>) chemical.getEnergyContainers(null).getFirst();
        var fluidEnergy = (MachineEnergyContainer<?>) fluid.getEnergyContainers(null).getFirst();
        int ticks = ((TileEntityProgressMachine<?>) fluid).getTicksRequired();
        long gasCost = gasEnergy.getEnergyPerTick();
        long fluidCost = fluidEnergy.getEnergyPerTick() * ticks;
        test.assertTrue(gasCost == 100 && fluidCost == 4_000, "Unmodified KubeJS recipe costs");
        test.startSequence().thenExecuteAfter(5, () -> {
            test.assertTrue(gasSink.isEmpty() && fluidSink.isEmpty() && gases.getFirst().getStored() == 20
                  && liquids.getFirst().getFluidAmount() == 200, "Unpowered receivers got " + gasSink.getStored()
                  + " chemical and " + fluidSink.getFluidAmount() + " mB fluid");
            chemConfig.setEjecting(false);
            fluidConfig.setEjecting(false);
            gasEnergy.setEnergy(gasCost);
            fluidEnergy.setEnergy(fluidCost);
        }).thenExecuteAfter(ticks + 5, () -> {
            test.assertTrue(gasEnergy.isEmpty() && fluidEnergy.isEmpty(), "Each converter must pay for exactly one operation");
            test.assertTrue(gasSink.isEmpty() && fluidSink.isEmpty() && gases.getLast().getStored() == 7
                  && liquids.getLast().getFluidAmount() == 75, "Disabled ejection must retain both products");
            gasSink.setStack(MekanismChemicals.OXYGEN.asStack(gasSink.getCapacity()));
            fluidSink.setStack(new FluidStack(Fluids.WATER, fluidSink.getCapacity()));
            chemConfig.setEjecting(true);
            fluidConfig.setEjecting(true);
        }).thenExecuteAfter(5, () -> {
            test.assertTrue(gases.getLast().getStored() == 7 && liquids.getLast().getFluidAmount() == 75, "Blocked sinks must retain the paid products");
            gasSink.setEmpty();
            fluidSink.setEmpty();
        }).thenExecuteAfter(5, () -> {
            test.assertTrue(gasSink.getStack().is(MekanismChemicals.HYDROGEN.get()) && gasSink.getStored() == 7 && gases.getLast().isEmpty(), "Hydrogen output");
            test.assertTrue(fluidSink.getFluid().getFluid() == MekanismFluids.BRINE.asStack(1).getFluid()
                  && fluidSink.getFluidAmount() == 75 && liquids.getLast().isEmpty(), "Brine output");
            test.assertTrue(gases.getFirst().getStored() == 10 && liquids.getFirst().getFluidAmount() == 100, "Only the recipe may consume the feed");
            side(chemical, TransmissionType.CHEMICAL, RelativeSide.RIGHT, DataType.OUTPUT);
            side(fluid, TransmissionType.FLUID, RelativeSide.RIGHT, DataType.OUTPUT);
            gasEnergy.setEnergy(gasCost);
            fluidEnergy.setEnergy(fluidCost);
        }).thenExecuteAfter(ticks + 5, () -> {
            test.assertTrue(gasSink.getStored() == 14 && fluidSink.getFluidAmount() == 150, "Dedicated outputs must deliver the second batch exactly once");
            test.assertTrue(gases.stream().allMatch(tank -> tank.isEmpty()) && liquids.stream().allMatch(tank -> tank.isEmpty())
                  && gasEnergy.isEmpty() && fluidEnergy.isEmpty(), "Both batches must be fully paid and settled");
            LogUtils.getLogger().info("MKE_CUSTOM_EJECTION shared=7H/75brine dedicated=7H/75brine idle_leak=0 total=14H/150brine cost_per_batch={}/{}J",
                  gasCost, fluidCost);
        }).thenSucceed();
    }

    private static TileEntityConfigurableMachine place(ServerLevel level, BlockPos pos, String id) {
        var block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("mketestcustom", id)).orElseThrow();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        return (TileEntityConfigurableMachine) level.getBlockEntity(pos);
    }

    private static void side(ISideConfiguration tile, TransmissionType type, RelativeSide side, DataType role) {
        tile.getConfig().getConfig(type).setDataType(role, side);
        tile.getConfig().sideChanged(type, side);
    }
}
