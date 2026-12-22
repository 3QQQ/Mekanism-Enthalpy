package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.factory.TileEntitySawingFactory;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import mekanism.common.tier.FactoryTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpyindustryqa")
@PrefixGameTestTemplate(false)
public final class IndustryIntegrationTest {
    private static BlockPos pos(GameTestHelper t) { return t.absolutePos(new BlockPos(1, 2, 1)).above(7); }
    private static ServerPlayer player(GameTestHelper t) {
        var p = t.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(p.connection.getConnection());
        var at = pos(t);
        p.moveTo(at.getX()+0.5, at.getY()+2, at.getZ()+0.5, 0, 90);
        return p;
    }

    private static void remove(ServerPlayer p) { p.serverLevel().getServer().getPlayerList().remove(p); }
    private static void fit(GameTestHelper t, TileEntityMekanism tile, ItemStack part) {
        t.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack())
              == MachineUpgrades.InstallResult.INSTALLED, "Install integral " + tile.getBlockState());
        var result = MachineUpgrades.installAugment(tile, 0, part);
        t.assertTrue(result == MachineUpgrades.InstallResult.INSTALLED, "Specialization " + part + " " + result);
    }

    private static void tick(GameTestHelper t, TileEntityMekanism tile, int times) {
        for (int i = 0; i < times; i++) TileEntityMekanism.tickServer(t.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }

    private static TileEntityMekanism restore(GameTestHelper t, TileEntityMekanism tile) {
        var level = t.getLevel();
        var saved = tile.saveWithFullMetadata(level.registryAccess());
        var next = (TileEntityMekanism) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(next);
        return next;
    }

    private static CombustionDynamoTile dynamo(GameTestHelper t, BlockPos pos, Variant variant) {
        t.getLevel().setBlockAndUpdate(pos, variant.block().defaultBlockState());
        return (CombustionDynamoTile) t.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "phase2", batch = "steamModes")
    public static void directSteamStopsDryAndHonoursPaidFuel(GameTestHelper t) {
        var machine = dynamo(t, pos(t), Variant.STEAM);
        machine.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL));
        tick(t, machine, 2);
        t.assertTrue(machine.burnRemaining() == 0 && machine.energy().isEmpty()
              && machine.getInventorySlots(null).getFirst().getCount() == 1, "Dry ignition");
        var fill = t.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos(t), RelativeSide.LEFT.getDirection(machine.getDirection()));
        t.assertTrue(fill != null && fill.fill(new FluidStack(Fluids.LAVA, 200), FluidAction.EXECUTE) == 0
              && fill.fill(new FluidStack(Fluids.WATER, 40), FluidAction.EXECUTE) == 40, "Water face");
        tick(t, machine, 1);
        t.assertTrue(machine.generatedLastTick() == 48 && machine.energy().getEnergy() == 48, "Actual steam-electric rate");
        tick(t, machine, 69);
        t.assertTrue(machine.energy().getEnergy() == 1920 && machine.generatedLastTick() == 0 && machine.burnRemaining() == 160, "Dry pause");
        var restored = (CombustionDynamoTile) restore(t, machine);
        restored.water().setStack(new FluidStack(Fluids.WATER, 160));
        fit(t, restored, EnthalpyItems.BOILER_AUGMENT.toStack());
        tick(t, restored, 160);
        t.assertTrue(restored.energy().getEnergy() == 9600 && restored.burnRemaining() == 0
              && restored.steam().isEmpty() && restored.water().isEmpty(), "Changed mode repriced paid fuel");
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "steamPipe", timeoutTicks = 360)
    public static void boilerFeedsTurbineThroughMekanismTube(GameTestHelper t) {
        var level = t.getLevel();
        var source = dynamo(t, pos(t), Variant.SOLID);
        var coil = RelativeSide.BACK.getDirection(source.getDirection());
        var turbine = dynamo(t, pos(t).relative(coil, 2), Variant.STEAM);
        fit(t, source, EnthalpyItems.BOILER_AUGMENT.toStack());
        fit(t, turbine, EnthalpyItems.TURBINE_AUGMENT.toStack());
        level.setBlockAndUpdate(pos(t).relative(coil), MekanismBlocks.BASIC_PRESSURIZED_TUBE.get().defaultBlockState());
        source.water().setStack(new FluidStack(Fluids.WATER, 250));
        source.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL));
        t.runAfterDelay(290, () -> {
            t.assertTrue(source.energy().isEmpty() && source.water().getFluidAmount() == 50 && source.steam().isEmpty()
                  && turbine.steam().isEmpty() && turbine.energy().getEnergy() == 6400,
                  "Boiler water " + source.water().getFluidAmount() + " steam " + source.steam().getStored() + "/"
                  + turbine.steam().getStored() + " electricity " + turbine.energy().getEnergy());
            t.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "steamLimits")
    public static void boilerCannotOverfillOrChangePaidMode(GameTestHelper t) {
        var tile = dynamo(t, pos(t), Variant.STEAM);
        fit(t, tile, EnthalpyItems.BOILER_AUGMENT.toStack());
        tile.steam().setStack(new ChemicalStack(MekanismChemicals.STEAM, 32000));
        tile.water().setStack(new FluidStack(Fluids.WATER, 250));
        tile.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL));
        tick(t, tile, 2);
        t.assertTrue(tile.burnRemaining() == 0 && tile.water().getFluidAmount() == 250 && !tile.getInventorySlots(null).getFirst().isEmpty(), "Full steam");
        tile.steam().extract(32, Action.EXECUTE, AutomationType.INTERNAL);
        tick(t, tile, 45);
        var next = (CombustionDynamoTile) restore(t, tile);
        t.assertTrue(next.steam().getStored() == 32000 && next.water().getFluidAmount() == 218 && next.burnRemaining() == 168, "Boiler save");
        MachineUpgrades.removeAugment(next, 0);
        next.steam().extract(32000, Action.EXECUTE, AutomationType.INTERNAL);
        tick(t, next, 168);
        t.assertTrue(next.energy().isEmpty() && next.generatedLastTick() == 0 && next.steam().getStored() == 168 && next.water().getFluidAmount() == 50, "Double spend");
        t.assertTrue(MachineUpgrades.installAugment(next, 0, EnthalpyItems.TURBINE_AUGMENT.toStack()) == MachineUpgrades.InstallResult.INSTALLED, "Turbine");
        next.energy().setEnergy(next.energy().getMaxEnergy());
        tick(t, next, 2);
        t.assertTrue(next.steam().getStored() == 168 && next.generatedLastTick() == 0, "Full turbine");
        next.energy().setEnergy(next.energy().getMaxEnergy() - 128);
        tick(t, next, 1);
        t.assertTrue(next.steam().getStored() == 164 && next.generatedLastTick() == 128, "Turbine meter");
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "steamEjection")
    public static void turbineHoldsFeedWhileSendingElectricityAndReleasesSteamAfterRemoval(GameTestHelper t) {
        var level = t.getLevel();
        var origin = pos(t);
        var turbine = dynamo(t, origin, Variant.STEAM);
        fit(t, turbine, EnthalpyItems.TURBINE_AUGMENT.toStack());
        Direction facing = turbine.getDirection();
        Direction coil = RelativeSide.BACK.getDirection(facing);
        level.setBlockAndUpdate(origin.relative(coil), MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) level.getBlockEntity(origin.relative(coil));
        var electric = cube.getConfig().getConfig(TransmissionType.ENERGY);
        electric.setDataType(DataType.INPUT, RelativeSide.fromDirections(cube.getDirection(), coil.getOpposite()));
        electric.setEjecting(false);

        var gas = turbine.getConfig().getConfig(TransmissionType.CHEMICAL);
        gas.setDataType(DataType.OUTPUT, RelativeSide.RIGHT);
        turbine.getConfig().sideChanged(TransmissionType.CHEMICAL, RelativeSide.RIGHT);
        var outlet = RelativeSide.RIGHT.getDirection(facing);
        level.setBlockAndUpdate(origin.relative(outlet), MekanismBlocks.BASIC_CHEMICAL_TANK.get().defaultBlockState());
        var receiver = (TileEntityChemicalTank) level.getBlockEntity(origin.relative(outlet));
        var receiverConfig = receiver.getConfig().getConfig(TransmissionType.CHEMICAL);
        receiverConfig.setDataType(DataType.INPUT, RelativeSide.fromDirections(receiver.getDirection(), outlet.getOpposite()));
        receiverConfig.setEjecting(false);
        var tank = receiver.getChemicalTanks(null).getFirst();
        var inlet = level.getCapability(mekanism.common.capabilities.Capabilities.CHEMICAL.block(), origin, RelativeSide.LEFT.getDirection(facing));
        t.assertTrue(inlet != null && inlet.insertChemical(MekanismChemicals.STEAM.asStack(160), Action.EXECUTE).isEmpty(), "Fill through the feed side");
        t.runAfterDelay(6, () -> {
            long steam = turbine.steam().getStored();
            long joules = turbine.energy().getEnergy() + cube.getEnergyContainer().getEnergy();
            t.assertTrue(steam > 0 && steam < 160 && tank.isEmpty() && cube.getEnergyContainer().getEnergy() > 0
                  && joules == (160 - steam) * 32, "Turbine must retain steam, export electricity and pay for each mB");
            t.assertTrue(MachineUpgrades.removeAugment(turbine, 0).is(EnthalpyItems.TURBINE_AUGMENT.get()), "Remove the turbine");
            t.runAfterDelay(6, () -> {
                t.assertTrue(turbine.steam().isEmpty() && tank.getStored() == steam && cube.getEnergyContainer().getEnergy() == joules,
                      "Same configured outlet must now export the exact residual steam");
                t.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "reflux")
    public static void refluxFactoryLocksYieldAndCostPerLane(GameTestHelper t) {
        var level = t.getLevel();
        level.setBlockAndUpdate(pos(t), FractionatorBlocks.Variant.BASIC.block().defaultBlockState());
        var factory = (FractionatorTile) level.getBlockEntity(pos(t));
        fit(t, factory, EnthalpyItems.REFLUX_AUGMENT.toStack());
        factory.tank(0, 0).setStack(EnthalpyFluids.CRUDE_OIL.asStack(300));
        factory.energy().setEnergy(50000);
        tick(t, factory, 8);
        var next = (FractionatorTile) restore(t, factory);
        MachineUpgrades.removeAugment(next, 0);
        tick(t, next, 100);
        t.assertTrue(next.fluidPort(1).getFluidAmount() == 225 && next.fluidPort(2).getFluidAmount() == 75
              && next.energy().getEnergy() == 23000, "Factory " + next.fluidPort(1).getFluidAmount() + "/"
              + next.fluidPort(2).getFluidAmount() + " J=" + next.energy().getEnergy());
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "resin", timeoutTicks = 520)
    public static void resinFromNativeSawAndFactoryIsExtractOnly(GameTestHelper t) {
        var level = t.getLevel();
        var pos = pos(t);
        level.setBlockAndUpdate(pos, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(2), MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SAWING).get().defaultBlockState());
        var saw = (TileEntityPrecisionSawmill) level.getBlockEntity(pos);
        var factory = (TileEntitySawingFactory) level.getBlockEntity(pos.east(2));
        for (var tile : new TileEntityMekanism[]{saw, factory}) {
            fit(t, tile, EnthalpyItems.RESIN_AUGMENT.toStack());
            tile.getEnergyContainers(null).getFirst().setEnergy(tile.getEnergyContainers(null).getFirst().getMaxEnergy());
            tile.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.OAK_LOG));
        }
        factory.getInventorySlots(null).get(3).setStack(new ItemStack(Items.OAK_LOG));
        factory.getInventorySlots(null).get(6).setStack(new ItemStack(Items.OAK_LOG));
        t.runAfterDelay(220, () -> {
            var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.DOWN);
            var multi = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.east(2), Direction.DOWN);
            t.assertTrue(tank != null && multi != null && tank.getFluidInTank(0).getAmount() == 3
                  && multi.getFluidInTank(0).getAmount() == 9, "Resin single " + (tank == null ? "null" : tank.getFluidInTank(0))
                  + " factory " + (multi == null ? "null" : multi.getFluidInTank(0)));
            t.assertTrue(tank.fill(EnthalpyFluids.RESIN.asStack(10), FluidAction.EXECUTE) == 0, "Resin input leak");
            var loaded = (TileEntityPrecisionSawmill) restore(t, saw);
            var port = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.DOWN);
            t.assertTrue(port.drain(100, FluidAction.SIMULATE).getAmount() == 3, "Saved tank");
            loaded.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
            loaded.getInventorySlots(null).get(2).setStack(ItemStack.EMPTY);
            loaded.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.BIRCH_LOG));
            loaded.getEnergyContainer().setEnergy(loaded.getEnergyContainer().getMaxEnergy());
            long before = loaded.getEnergyContainer().getEnergy();
            t.runAfterDelay(7, () -> {
                t.assertTrue(loaded.getEnergyContainer().getEnergy() == before && loaded.getInventorySlots(null).getFirst().getCount() == 1,
                      "Mixed sap must pause before charging");
                port.drain(100, FluidAction.EXECUTE);
                t.runAfterDelay(220, () -> {
                    t.assertTrue(loaded.getInventorySlots(null).getFirst().isEmpty() && !port.getFluidInTank(0).isEmpty(), "Drain did not resume");
                    t.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "materialConverterRemoval")
    public static void retiredConvertersAreNotRegistered(GameTestHelper t) {
        for (String path : List.of("material_converter", "material_lexicon")) {
            var id = ResourceLocation.fromNamespaceAndPath("mekenthalpy", path);
            t.assertTrue(!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id)
                  && !net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id)
                  && !net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.containsKey(id)
                  && t.getLevel().getRecipeManager().byKey(id).isEmpty(), "Retired converter " + id);
        }
        t.succeed();
    }

    private static UseOnContext context(ServerPlayer p, BlockPos at) {
        return new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(at.getCenter(), Direction.UP, at, false));
    }

    @GameTest(template = "phase2", batch = "fieldHeat")
    public static void portableFluidsCoolingAndIgnition(GameTestHelper t) {
        var level = t.getLevel();
        var p = player(t);
        var at = pos(t);
        try {
            level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
            for (var tool : new ItemStack[]{InnovationItems.PUMP.toStack(), InnovationItems.CHILLER.toStack(), InnovationItems.SPONGE.toStack()}) {
                boolean sponge = tool.is(InnovationItems.SPONGE.get());
                boolean cold = tool.is(InnovationItems.CHILLER.get());
                var energy = tool.getCapability(Capabilities.EnergyStorage.ITEM);
                if (!sponge) energy.receiveEnergy(2000, false);
                p.setItemInHand(InteractionHand.MAIN_HAND, tool);
                level.setBlockAndUpdate(at, (sponge ? Blocks.LAVA : Blocks.WATER).defaultBlockState());
                if (sponge) level.setBlockAndUpdate(at.east(), Blocks.LAVA.defaultBlockState());
                tool.getItem().use(level, p, InteractionHand.MAIN_HAND);
                if (cold) {
                    t.assertTrue(level.getBlockState(at).is(dev.mekenthalpy.config.FieldToolServerConfig.permanentIce() ? Blocks.ICE : Blocks.FROSTED_ICE) && energy.getEnergyStored() == 1600, "Freeze");
                } else {
                    var tank = tool.getCapability(Capabilities.FluidHandler.ITEM);
                    t.assertTrue(level.isEmptyBlock(at) && tank.getFluidInTank(0).getAmount() == (sponge ? 2000 : 1000)
                          && (sponge ? tank.getFluidInTank(0).is(Fluids.LAVA) : energy.getEnergyStored() == 1900), "Pick up " + tool);
                }
            }
            var fire = InnovationItems.IGNITER.toStack();
            p.setItemInHand(InteractionHand.MAIN_HAND, fire);
            var energy = fire.getCapability(Capabilities.EnergyStorage.ITEM);
            energy.receiveEnergy(400, false);
            fire.getItem().useOn(context(p, at.below()));
            t.assertTrue(level.getBlockState(at).is(Blocks.FIRE) && energy.getEnergyStored() == 300, "Ignition");
            t.succeed();
        } finally { remove(p); }
    }

    @GameTest(template = "phase2", batch = "fieldPower")
    public static void transfuserMovesOnlyAcceptedEnergy(GameTestHelper t) {
        var p = player(t);
        try {
            var level = t.getLevel();
            var tool = InnovationItems.TRANSFUSER.toStack();
            var cell = InnovationItems.CAPACITOR.toStack();
            var power = cell.getCapability(Capabilities.EnergyStorage.ITEM);
            var own = tool.getCapability(Capabilities.EnergyStorage.ITEM);
            power.receiveEnergy(700, false);
            p.setItemInHand(InteractionHand.MAIN_HAND, tool);
            p.setItemInHand(InteractionHand.OFF_HAND, cell);
            tool.getItem().use(level, p, InteractionHand.MAIN_HAND);
            t.assertTrue(own.getEnergyStored() > 0 && own.getEnergyStored() + power.getEnergyStored() == 700, "Intake");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            p.setShiftKeyDown(true);
            tool.getItem().use(level, p, InteractionHand.MAIN_HAND);
            p.setShiftKeyDown(false);
            p.setItemInHand(InteractionHand.OFF_HAND, cell);
            tool.getItem().use(level, p, InteractionHand.MAIN_HAND);
            t.assertTrue(own.getEnergyStored() == 0 && power.getEnergyStored() == 700, "Output");
            t.succeed();
        } finally { remove(p); }
    }

    @GameTest(template = "phase2", batch = "industryRecipes")
    public static void industryCraftsLoad(GameTestHelper t) {
        for (String id : new String[]{"steam_dynamo","boiler_conversion_augment","turbine_conversion_augment",
              "reflux_column_augment","resin_funnel_augment","fluivac",
              "flux_transfuser","flux_chiller","flux_igniter","heatproof_sponge"}) {
            var recipe = t.getLevel().getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:" + id)).orElseThrow();
            t.assertTrue(!recipe.value().isIncomplete(), "Missing ingredient " + id);
        }
        t.succeed();
    }
    @GameTest(template = "phase2", batch = "sawBackpressure")
    public static void insufficientResinSpacePreservesLogAndTankAcrossDismantling(GameTestHelper t) {
        var level = t.getLevel();
        var at = pos(t);
        level.setBlockAndUpdate(at, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
        var saw = (TileEntityPrecisionSawmill) level.getBlockEntity(at);
        fit(t, saw, EnthalpyItems.RESIN_AUGMENT.toStack());
        var component = dev.mekenthalpy.integration.mekanism.NativeProcessingExperience.find(saw);
        var data = new net.minecraft.nbt.CompoundTag();
        data.put("resin", EnthalpyFluids.RESIN.asStack(7999).save(level.registryAccess()));
        component.deserialize(data, level.registryAccess());
        saw.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.OAK_LOG));
        saw.getEnergyContainer().setEnergy(10000);
        t.runAfterDelay(9, () -> {
            t.assertTrue(saw.getInventorySlots(null).getFirst().getCount() == 1 && saw.getEnergyContainer().getEnergy() == 10000,
                  "Full resin outlet must stop before payment");
            var drops = Block.getDrops(saw.getBlockState(), level, at, saw, null, new ItemStack(Items.DIAMOND_PICKAXE));
            var stack = drops.stream().filter(x -> x.is(MekanismBlocks.PRECISION_SAWMILL.get().asItem())).findFirst().orElseThrow();
            level.removeBlock(at, false);
            level.setBlockAndUpdate(at, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
            var placed = (TileEntityPrecisionSawmill) level.getBlockEntity(at);
            placed.applyComponentsFromItemStack(InnovationEquipmentTest.reload(t, stack));
            var out = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
            t.assertTrue(out != null && out.drain(9000, FluidAction.EXECUTE).getAmount() == 7999
                  && out.drain(1, FluidAction.EXECUTE).isEmpty(), "Carried resin balance");
            t.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "portablePorts")
    public static void pumpAndTransfuserRespectRealBlockLimits(GameTestHelper t) {
        var p = player(t);
        try {
            var level = t.getLevel();
            var at = pos(t);
            level.setBlockAndUpdate(at, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            var source = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.UP);
            source.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
            var pump = InnovationItems.PUMP.toStack();
            p.setItemInHand(InteractionHand.MAIN_HAND, pump);
            var power = pump.getCapability(Capabilities.EnergyStorage.ITEM);
            power.receiveEnergy(1000, false);
            InnovationItems.PUMP.get().onItemUseFirst(pump, context(p, at));
            InnovationItems.PUMP.get().onItemUseFirst(pump, context(p, at));
            var carried = pump.getCapability(Capabilities.FluidHandler.ITEM);
            t.assertTrue(carried.getFluidInTank(0).getAmount() == 1000 && source.getFluidInTank(0).isEmpty()
                  && power.getEnergyStored() == 900, "Empty source incorrectly charged");
            p.setShiftKeyDown(true);
            for (int i=0;i<2;i++) pump.getItem().use(level, p, InteractionHand.MAIN_HAND);
            p.setShiftKeyDown(false);
            InnovationItems.PUMP.get().onItemUseFirst(pump, context(p, at));
            t.assertTrue(carried.getFluidInTank(0).isEmpty() && source.getFluidInTank(0).getAmount() == 1000,
                  "Return to tank");
            level.setBlockAndUpdate(at, dev.mekenthalpy.transit.Transit.Device.CHARGE.block().defaultBlockState());
            var plate = (dev.mekenthalpy.transit.TransitTile) level.getBlockEntity(at);
            plate.setEnergy(0, plate.getMaxEnergy(0) - 250);
            var transfer = InnovationItems.TRANSFUSER.toStack();
            p.setItemInHand(InteractionHand.MAIN_HAND, transfer);
            var buffer = transfer.getCapability(Capabilities.EnergyStorage.ITEM);
            buffer.receiveEnergy(500, false);
            p.setShiftKeyDown(true);
            transfer.getItem().use(level, p, InteractionHand.MAIN_HAND);
            p.setShiftKeyDown(false);
            InnovationItems.TRANSFUSER.get().onItemUseFirst(transfer, context(p, at));
            t.assertTrue(plate.getNeededEnergy(0) == 0 && buffer.getEnergyStored() == 400, "Partial block acceptance");
            t.succeed();
        } finally { remove(p); }
    }

    @GameTest(template = "phase2", batch = "cryoDuct")
    public static void highRateDuctsRespectBasicSegmentsAndDestination(GameTestHelper t) {
        var level = t.getLevel();
        var at = pos(t);
        var ducts = dev.mekenthalpy.duct.Ducts.CRYO.get().defaultBlockState();
        level.setBlockAndUpdate(at, ducts);
        level.setBlockAndUpdate(at.east(), ducts);
        level.setBlockAndUpdate(at.east(2), dev.mekenthalpy.transit.Transit.Device.CHARGE.block().defaultBlockState());
        var sink = (dev.mekenthalpy.transit.TransitTile) level.getBlockEntity(at.east(2));
        var cap = mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block();
        var input = level.getCapability(cap, at, Direction.WEST);
        t.assertTrue(input.insertEnergy(200000, Action.SIMULATE) == 0 && sink.getEnergy(0) == 0, "Simulate cryo");
        t.assertTrue(input.insertEnergy(200000, Action.EXECUTE) == 0 && sink.getEnergy(0) == 200000, "Cryo transfer");
        t.assertTrue(input.insertEnergy(100000, Action.EXECUTE) == 44000 && sink.getEnergy(0) == 256000, "Capacity");
        sink.setEnergy(0, 0);
        level.setBlockAndUpdate(at.east(), dev.mekenthalpy.duct.Ducts.ENERGY.get().defaultBlockState());
        t.runAfterDelay(2, () -> {
            var port = level.getCapability(cap, at, Direction.WEST);
            t.assertTrue(port.insertEnergy(200000, Action.EXECUTE) == 168000 && sink.getEnergy(0) == 32000, "Mixed segment limit");
            t.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "lightingRelay")
    public static void lampCopiesSettingsAndRelayExpires(GameTestHelper t) {
        var level = t.getLevel();
        var at = pos(t);
        var player = player(t);
        try {
            var lamp = dev.mekenthalpy.transit.IndustrialLighting.LUMIUM.get();
            var relay = dev.mekenthalpy.transit.Transit.Device.RELAY.block();
            level.setBlockAndUpdate(at, lamp.defaultBlockState());
            var card = level.getCapability(mekanism.common.capabilities.Capabilities.CONFIG_CARD, at, Direction.UP);
            var settings = new net.minecraft.nbt.CompoundTag();
            settings.putInt("color", net.minecraft.world.item.DyeColor.CYAN.getId());
            settings.putString("mode", "signal");
            card.setConfigurationData(level.registryAccess(), player, settings);
            t.assertTrue(!level.getBlockState(at).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT), "Lamp off");
            var source = at.east(4);
            var target = at.east();
            for (var place : new BlockPos[]{source,target}) {
                level.setBlockAndUpdate(place, relay.defaultBlockState());
                relay.setPlacedBy(level, place, relay.defaultBlockState(), player, new ItemStack(relay));
            }
            var link = dev.mekenthalpy.transit.Transit.LINK.toStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, link);
            player.setShiftKeyDown(false);
            t.assertTrue(link.getItem().useOn(context(player,target)).consumesAction()
                  && link.getItem().useOn(context(player,source)).consumesAction(), "Relay bind");
            var transmitter = (dev.mekenthalpy.transit.TransitTile) level.getBlockEntity(source);
            transmitter.setEnergy(0,1000);
            level.setBlockAndUpdate(source.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            t.runAfterDelay(5, () -> {
                t.assertTrue(level.getBlockState(at).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                      && level.getBlockState(at).getValue(dev.mekenthalpy.transit.IndustrialLighting.COLOR) == net.minecraft.world.item.DyeColor.CYAN
                      && transmitter.getEnergy(0) < 1000, "Remote signal and light");
                level.removeBlock(source.east(),false);
                t.runAfterDelay(5, () -> {
                    try {
                        t.assertTrue(!level.getBlockState(at).getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT), "Signal release");
                        t.succeed();
                    } finally { remove(player); }
                });
            });
        } catch (RuntimeException e) { remove(player); throw e; }
    }

    @GameTest(template = "phase2", batch = "resinUpgrade")
    public static void nativeSawmillUpgradePreservesLiquid(GameTestHelper t) {
        var at = pos(t);
        var level = t.getLevel();
        level.setBlockAndUpdate(at, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
        var saw = (TileEntityPrecisionSawmill) level.getBlockEntity(at);
        var component = dev.mekenthalpy.integration.mekanism.NativeProcessingExperience.find(saw);
        var data = new net.minecraft.nbt.CompoundTag();
        data.put("resin", EnthalpyFluids.RESIN.asStack(197).save(level.registryAccess()));
        component.deserialize(data, level.registryAccess());
        var paid = saw.getUpgradeData(level.registryAccess());
        level.setBlockAndUpdate(at, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SAWING).get().defaultBlockState());
        var factory = (TileEntitySawingFactory) level.getBlockEntity(at);
        factory.parseUpgradeData(level.registryAccess(), paid);
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, at, Direction.DOWN);
        t.assertTrue(tank != null && tank.drain(200, FluidAction.SIMULATE).getAmount() == 197, "Resin lost during native upgrade");
        t.succeed();
    }

    @GameTest(template = "phase2", batch = "fluidMinerals")
    public static void newDepositsResolveAndHaveRealMeltingRecipes(GameTestHelper t) {
        var level = t.getLevel();
        var server = level.getServer();
        var ids = new String[]{"destabilized_redstone_mineral", "energized_glowstone_mineral", "resonant_ender_mineral"};
        var worlds = new net.minecraft.server.level.ServerLevel[]{level, server.getLevel(net.minecraft.world.level.Level.NETHER), server.getLevel(net.minecraft.world.level.Level.END)};
        var outputs = new int[]{400,500,500};
        for (int i=0;i<ids.length;i++) {
            var key = ResourceLocation.parse("mekenthalpy:" + ids[i]);
            var rules = dev.mekenthalpy.miner.VeinRules.get(worlds[i]);
            var zone = rules.zone(worlds[i]);
            var vein = rules.existing(zone, key);
            t.assertTrue(vein != null && !rules.products(vein).isEmpty(), "Missing deposit " + key);
            var holder = level.getRecipeManager().byKey(key.withPrefix("rock_melting/")).orElseThrow();
            var recipe = (dev.mekenthalpy.recipe.RockMeltingRecipe) holder.value();
            var at = pos(t).east(i * 2);
            level.setBlockAndUpdate(at, dev.mekenthalpy.machine.RockMelterBlocks.BLOCK.get().defaultBlockState());
            var melter = (dev.mekenthalpy.machine.RockMelterTile) level.getBlockEntity(at);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElseThrow();
            melter.getInventorySlots(null).get(1).setStack(new ItemStack(item));
            // Supply the full batch across several ticks rather than bypassing native buffer capacity.
            for (int n=0;n<150;n++) {
                if (melter.getInventorySlots(null).get(1).isEmpty()) break;
                melter.energy().setEnergy(melter.energy().getMaxEnergy());
                tick(t, melter, 1);
            }
            t.assertTrue(melter.outputTank(0).getFluidAmount() == outputs[i], "Melting " + key);
        }
        t.succeed();
    }
}
