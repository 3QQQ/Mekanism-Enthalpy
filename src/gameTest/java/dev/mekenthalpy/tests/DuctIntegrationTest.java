package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.duct.DuctTile;
import dev.mekenthalpy.duct.Ducts;
import dev.mekenthalpy.item.filter.IngressFilter;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import mekanism.api.Action;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyductqa")
@PrefixGameTestTemplate(false)
public final class DuctIntegrationTest {
    private static BlockPos start(GameTestHelper t) { return t.absolutePos(new BlockPos(1, 2, 1)).above(6); }

    private static DuctTile duct(GameTestHelper t, BlockPos at, Block block) {
        t.getLevel().setBlockAndUpdate(at, block.defaultBlockState());
        return (DuctTile) t.getLevel().getBlockEntity(at);
    }

    private static BarrelBlockEntity barrel(GameTestHelper t, BlockPos at) {
        t.getLevel().setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState());
        return (BarrelBlockEntity) t.getLevel().getBlockEntity(at);
    }

    private static ItemStack only(ItemStack sample) {
        var card = IngressFilterItem.ITEM.toStack();
        IngressFilterItem.write(card, IngressFilter.OPEN.withItem(0, sample).withFlags(IngressFilter.ALLOW));
        return card;
    }

    @GameTest(template = "phase2")
    public static void branchFilterSplitMergeAndRecipes(GameTestHelper t) {
        var level = t.getLevel();
        for (String id : new String[]{"item_duct","fluid_duct","energy_duct","duct_servo","duct_turbo_servo",
              "duct_retriever","duct_cap","duct_regulator"}) {
            t.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:" + id)).isPresent(), id);
        }
        var pos = start(t);
        var a = duct(t, pos, Ducts.ITEM.get());
        var b = duct(t, pos.east(), Ducts.ITEM.get());
        var c = duct(t, pos.east(2), Ducts.ITEM.get());
        var coal = barrel(t, pos.south());
        var iron = barrel(t, pos.east(3));
        var ingots = new ItemStack(Items.IRON_INGOT, 24);
        t.assertTrue(a.attach(Direction.SOUTH, only(new ItemStack(Items.COAL)))
              && c.attach(Direction.EAST, only(ingots)) && !c.attach(Direction.WEST, Ducts.SERVO.toStack()), "Filter sockets");
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        t.assertTrue(input.insertItem(0, ingots, true).isEmpty() && iron.isEmpty(), "Simulation wrote cargo");
        t.assertTrue(input.insertItem(0, ingots, false).isEmpty() && iron.getItem(0).getCount() == 24 && coal.isEmpty(), "Wrong branch");
        t.assertTrue(b.attach(Direction.EAST, Ducts.STOP.toStack()) && input.insertItem(0, ingots, false).getCount() == 24,
              "Cap failed to split cached network");
        t.assertTrue(b.detach().is(Ducts.STOP.get()) && input.insertItem(0, ingots, false).isEmpty(), "Merge failed");
        level.removeBlock(pos.east(), false);
        t.assertTrue(input.insertItem(0, ingots, false).getCount() == 24 && iron.getItem(0).getCount() == 48, "Stale route");
        duct(t, pos.east(), Ducts.ITEM.get());
        t.assertTrue(input.insertItem(0, new ItemStack(Items.COAL, 7), false).isEmpty() && coal.getItem(0).getCount() == 7,
              "Coal branch");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void servoPersistsAndHonoursRedstoneAndFullOutput(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var src = barrel(t, pos.west());
        src.setItem(0, new ItemStack(Items.GOLD_INGOT, 64));
        src.setItem(1, new ItemStack(Items.IRON_INGOT, 64));
        var target = barrel(t, pos.east(2));
        for (int i = 0; i < target.getContainerSize(); i++) target.setItem(i, new ItemStack(Items.STONE, 64));
        var tile = duct(t, pos, Ducts.ITEM.get());
        duct(t, pos.east(), Ducts.ITEM.get());
        t.assertTrue(tile.attach(Direction.WEST, Ducts.SERVO.toStack())
              && tile.attach(Direction.WEST, only(src.getItem(1))), "Servo and filter");
        var saved = tile.saveWithFullMetadata(level.registryAccess());
        var restored = (DuctTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(restored);
        t.runAfterDelay(5, () -> {
            t.assertTrue(src.getItem(1).getCount() == 64, "Full target spent cargo");
            level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            target.setItem(0, ItemStack.EMPTY);
            t.runAfterDelay(4, () -> {
                t.assertTrue(target.getItem(0).isEmpty(), "Redstone failed");
                level.removeBlock(pos.above(), false);
                t.runAfterDelay(12, () -> {
                    t.assertTrue(src.getItem(0).getCount() == 64 && src.getItem(1).isEmpty()
                          && target.getItem(0).is(Items.IRON_INGOT) && target.getItem(0).getCount() == 64, "Servo accounting");
                    t.assertTrue(IngressFilterItem.read(restored.detach()).admits(new ItemStack(Items.IRON_INGOT))
                          && restored.detach().is(Ducts.SERVO.get()) && restored.detach().isEmpty(), "Removal");
                    t.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2")
    public static void retrieveOverRingWithoutReturningToSource(GameTestHelper t) {
        var pos = start(t);
        var src = barrel(t, pos.west());
        src.setItem(0, new ItemStack(Items.COAL, 21));
        src.setItem(1, new ItemStack(Items.COPPER_INGOT, 58));
        var target = barrel(t, pos.east(2));
        for (BlockPos p : new BlockPos[]{pos, pos.south(), pos.east().south()}) duct(t, p, Ducts.ITEM.get());
        var end = duct(t, pos.east(), Ducts.ITEM.get());
        t.assertTrue(end.attach(Direction.EAST, Ducts.RETRIEVER.toStack()) && end.attach(Direction.EAST, only(src.getItem(1))), "Retriever");
        t.runAfterDelay(7, () -> {
            t.assertTrue(target.getItem(0).is(Items.COPPER_INGOT) && target.getItem(0).getCount() == 58
                  && src.getItem(1).isEmpty() && src.getItem(0).getCount() == 21, "Ring retrieval");
            t.succeed();
        });
    }

    @GameTest(template = "phase2")
    public static void pumpBetweenMekanismTanksAndIsolateWrongFluid(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var state = MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState();
        level.setBlockAndUpdate(pos.west(), state);
        level.setBlockAndUpdate(pos.east(2), state);
        var from = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.west(), Direction.EAST);
        var to = level.getCapability(Capabilities.FluidHandler.BLOCK, pos.east(2), Direction.WEST);
        var water = new FluidStack(Fluids.WATER, 6000);
        t.assertTrue(from != null && to != null && from.fill(water, FluidAction.EXECUTE) == 6000, "Tank fill");
        var tile = duct(t, pos, Ducts.FLUID.get());
        var out = duct(t, pos.east(), Ducts.FLUID.get());
        var card = IngressFilterItem.FLUID.toStack();
        IngressFilterItem.write(card, IngressFilter.OPEN.withFluid(0, water).withFlags(IngressFilter.ALLOW));
        t.assertTrue(tile.attach(Direction.WEST, Ducts.TURBO.toStack()) && out.attach(Direction.EAST, card)
              && !out.attach(Direction.EAST, IngressFilterItem.ITEM.toStack()), "Turbo and filter");
        var input = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
        t.assertTrue(input.fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 0
              && input.fill(water, FluidAction.SIMULATE) == 4000 && to.getFluidInTank(0).isEmpty(), "Fluid simulation");
        t.runAfterDelay(7, () -> {
            t.assertTrue(from.getFluidInTank(0).isEmpty() && to.getFluidInTank(0).getAmount() == 6000,
                  "MEK tanks " + from.getFluidInTank(0) + " " + to.getFluidInTank(0));
            t.succeed();
        });
    }

    private static TileEntityEnergyCube cube(GameTestHelper t, BlockPos pos, DataType mode) {
        var level = t.getLevel();
        level.setBlockAndUpdate(pos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) level.getBlockEntity(pos);
        var config = cube.getConfig().getConfig(TransmissionType.ENERGY);
        config.setEjecting(false);
        for (var side : RelativeSide.values()) config.setDataType(mode, side);
        return cube;
    }

    @GameTest(template = "phase2")
    public static void nativeJoulesAndNeoForgeSharePortLimit(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var target = cube(t, pos.east(2), DataType.INPUT);
        var tile = duct(t, pos, Ducts.ENERGY.get());
        duct(t, pos.east(), Ducts.ENERGY.get());
        t.assertTrue(tile.attach(Direction.WEST, Ducts.REGULATOR.toStack()), "Regulator");
        var fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.WEST);
        var j = level.getCapability(mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), pos, Direction.WEST);
        var bank = target.getEnergyContainer();
        t.assertTrue(fe != null && j != null && fe.receiveEnergy(2000, true) == 2000 && bank.getEnergy() == 0, "FE simulation");
        t.assertTrue(fe.receiveEnergy(2000, false) == 2000 && bank.getEnergy() == 5000, "FE conversion");
        t.assertTrue(j.insertEnergy(5000, Action.SIMULATE) == 2000 && j.insertEnergy(5000, Action.EXECUTE) == 2000
              && bank.getEnergy() == 8000 && fe.receiveEnergy(10, false) == 0, "Shared limit");
        t.runAfterDelay(2, () -> {
            t.assertTrue(j.insertEnergy(8000, Action.EXECUTE) == 0 && bank.getEnergy() == 16000, "Budget reset");
            t.succeed();
        });
    }

    @GameTest(template = "phase2")
    public static void nativeCubesConservePowerThroughServo(GameTestHelper t) {
        var pos = start(t);
        var from = cube(t, pos.west(), DataType.OUTPUT).getEnergyContainer();
        var to = cube(t, pos.east(2), DataType.INPUT).getEnergyContainer();
        var tile = duct(t, pos, Ducts.ENERGY.get());
        duct(t, pos.east(), Ducts.ENERGY.get());
        from.setEnergy(18000);
        t.assertTrue(tile.attach(Direction.WEST, Ducts.SERVO.toStack()), "Servo");
        t.runAfterDelay(15, () -> {
            t.assertTrue(from.getEnergy() + to.getEnergy() == 18000 && to.getEnergy() > 0,
                  "Cube transfer " + from.getEnergy() + " + " + to.getEnergy());
            t.succeed();
        });
    }
    @GameTest(template = "phase2")
    public static void dismantlingKeepsExactlyOneModuleAndItsSamples(GameTestHelper t) {
        var pos = start(t);
        var level = t.getLevel();
        var tile = duct(t, pos, Ducts.ITEM.get());
        var card = only(new ItemStack(Items.EMERALD));
        t.assertTrue(tile.attach(Direction.DOWN, Ducts.TURBO.toStack()) && tile.attach(Direction.DOWN, card), "Fit");
        var drops = Block.getDrops(tile.getBlockState(), level, pos, tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
        t.assertTrue(drops.size() == 1 && drops.getFirst().getCount() == 1, "Duct must carry its parts once");
        var carried = InnovationEquipmentTest.reload(t, drops.getFirst());
        level.removeBlock(pos, false);
        var placed = duct(t, pos, Ducts.ITEM.get());
        placed.applyComponentsFromItemStack(carried);
        var returned = placed.detach();
        var rules = IngressFilterItem.read(returned);
        t.assertTrue(returned.is(IngressFilterItem.ITEM.get()) && rules.admits(new ItemStack(Items.EMERALD))
              && !rules.admits(new ItemStack(Items.COAL)), "Lost samples " + carried.getComponents());
        t.assertTrue(ItemStack.matches(returned, card) && rules.hashCode() == IngressFilterItem.read(card).hashCode(),
              "Filter changed after serialization");
        t.assertTrue(placed.detach().is(Ducts.TURBO.get()) && placed.detach().isEmpty(), "Missing or duplicated servo");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void rateLimitAndRoundRobinDoNotCountProbes(GameTestHelper t) {
        var pos = start(t);
        var a = barrel(t, pos.east());
        var b = barrel(t, pos.south());
        var tile = duct(t, pos, Ducts.ITEM.get());
        var port = t.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        ItemStack batch = new ItemStack(Items.COAL, 32);
        for (int i = 0; i < 8; i++) t.assertTrue(port.insertItem(0, batch, true).isEmpty(), "Probe");
        t.assertTrue(port.insertItem(0, batch, false).isEmpty() && port.insertItem(0, batch, false).isEmpty()
              && port.insertItem(0, batch, false).getCount() == 32 && a.getItem(0).getCount() == 32
              && b.getItem(0).getCount() == 32, "Round robin or ingress rate");
        t.assertTrue(tile.attach(Direction.WEST, Ducts.REGULATOR.toStack())
              && port.insertItem(0, batch, false).getCount() == 32, "Mount bypassed current tick");
        t.runAfterDelay(2, () -> {
            t.assertTrue(port.insertItem(0, batch, false).getCount() == 16
                  && port.insertItem(0, batch, false).getCount() == 32, "Regulated next tick");
            t.succeed();
        });
    }

    private static mekanism.api.energy.IStrictEnergyHandler power(GameTestHelper t, BlockPos pos, Direction face) {
        return t.getLevel().getCapability(mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), pos, face);
    }

    @GameTest(template = "phase2", timeoutTicks = 300)
    public static void bothCompositeLinesRunRealElementProcessing(GameTestHelper t) {
        var level = t.getLevel();
        for (String id : new String[]{"signalum_item_duct", "signalum_fluid_duct", "duct_distributor"}) {
            t.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:" + id)).isPresent(), id);
        }
        var machine = start(t);
        level.setBlockAndUpdate(machine, RockMelterBlocks.BLOCK.get().defaultBlockState());
        var melter = (RockMelterTile) level.getBlockEntity(machine);
        var left = RelativeSide.LEFT.getDirection(melter.getDirection());
        var feed = machine.relative(left, 2);
        duct(t, machine.relative(left), Ducts.SIGNALUM_ITEM.get());
        var input = duct(t, feed, Ducts.SIGNALUM_ITEM.get());
        var powder = EnthalpyItems.PYROTHEUM_DUST.toStack();
        t.assertTrue(input.attach(left, only(powder)), "Fit material filter");
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, feed, left);
        var electric = power(t, feed, left);
        t.assertTrue(items != null && electric != null
              && !items.insertItem(0, new ItemStack(Items.COBBLESTONE), false).isEmpty()
              && items.insertItem(0, powder, false).isEmpty()
              && electric.insertEnergy(10000, Action.EXECUTE) == 0, "One shared face feeds furnace");
        var second = machine.above(3);
        level.setBlockAndUpdate(second, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState());
        var chiller = (ColdFormerTile) level.getBlockEntity(second);
        var back = RelativeSide.BACK.getDirection(chiller.getDirection());
        var supply = second.relative(back, 2);
        duct(t, second.relative(back), Ducts.SIGNALUM_FLUID.get());
        duct(t, supply, Ducts.SIGNALUM_FLUID.get());
        t.runAfterDelay(110, () -> {
            var melt = melter.outputTank(0);
            t.assertTrue(melt.getFluidAmount() == 250 && melter.energy().getEnergy() == 0, "Melting");
            var liquid = level.getCapability(Capabilities.FluidHandler.BLOCK, supply, back);
            t.assertTrue(liquid != null && liquid.fill(melt.getFluid().copy(), FluidAction.SIMULATE) == 250
                  && chiller.getFluidTanks(null).getFirst().isEmpty(), "Fluid probe");
            int sent = liquid.fill(melt.getFluid().copy(), FluidAction.EXECUTE);
            melt.extract(sent, Action.EXECUTE, mekanism.api.AutomationType.INTERNAL);
            t.assertTrue(sent == 250 && melt.isEmpty() && power(t, supply, back).insertEnergy(18000, Action.EXECUTE) == 0,
                  "Fluid and power share one face");
            t.runAfterDelay(150, () -> {
                t.assertTrue(chiller.getFluidTanks(null).getFirst().isEmpty() && chiller.getInventorySlots(null).stream()
                      .anyMatch(slot -> slot.getStack().is(powder.getItem()) && slot.getCount() == 1), "Recover exactly one dust");
                t.succeed();
            });
        });
    }

    @GameTest(template = "phase2")
    public static void materialAndPowerUseIndependentGraphsAndLimits(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var input = duct(t, pos, Ducts.SIGNALUM_ITEM.get());
        var bridge = duct(t, pos.east(), Ducts.SIGNALUM_FLUID.get());
        duct(t, pos.east(2), Ducts.SIGNALUM_ITEM.get());
        var bank = cube(t, pos.east(3), DataType.INPUT).getEnergyContainer();
        var sink = barrel(t, pos.east(2).south());
        var cargo = new ItemStack(Items.COPPER_INGOT, 64);
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        var energy = power(t, pos, Direction.WEST);
        t.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.WEST) == null
              && items.insertItem(0, cargo, false).getCount() == 64 && energy.insertEnergy(1000, Action.EXECUTE) == 0,
              "Only electricity may cross the fluid bridge");
        t.assertTrue(bridge.attach(Direction.EAST, Ducts.STOP.toStack())
              && energy.insertEnergy(1200, Action.EXECUTE) == 1200, "Split failed");
        bridge.detach();
        t.assertTrue(energy.insertEnergy(1000, Action.EXECUTE) == 0, "Rejoin failed");
        duct(t, pos.east(), Ducts.ITEM.get());
        t.assertTrue(energy.insertEnergy(100, Action.EXECUTE) == 100 && items.insertItem(0, cargo, true).isEmpty(),
              "Plain material bridge leaked electricity");
        duct(t, pos.east(), Ducts.SIGNALUM_ITEM.get());
        t.assertTrue(input.attach(Direction.WEST, Ducts.REGULATOR.toStack())
              && items.insertItem(0, cargo, false).getCount() == 48 && sink.getItem(0).getCount() == 16
              && energy.insertEnergy(32000, Action.EXECUTE) == 2000 && bank.getEnergy() == 32000, "Budgets leaked");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void preferredOutputThenNormalThenOverflow(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var inlet = duct(t, pos, Ducts.ITEM.get());
        var end = duct(t, pos.east(), Ducts.ITEM.get());
        var ordinary = barrel(t, pos.south());
        var preferred = barrel(t, pos.east(2));
        var overflow = barrel(t, pos.north());
        var batch = new ItemStack(Items.IRON_INGOT, 8);
        t.assertTrue(end.attach(Direction.EAST, Ducts.DISTRIBUTOR.toStack()) && end.attach(Direction.EAST, only(batch))
              && inlet.attach(Direction.NORTH, Ducts.DISTRIBUTOR.toStack()), "Fit distributor");
        inlet.adjust();
        var port = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        t.assertTrue(port.insertItem(0, batch, false).isEmpty() && preferred.getItem(0).getCount() == 8
              && ordinary.isEmpty() && overflow.isEmpty(), "Priority was skipped");
        for (int i = 0; i < 27; i++) preferred.setItem(i, new ItemStack(Items.STONE, 64));
        t.assertTrue(port.insertItem(0, batch, false).isEmpty() && ordinary.getItem(0).getCount() == 8
              && overflow.isEmpty(), "Normal fallback");
        for (int i = 0; i < 27; i++) ordinary.setItem(i, new ItemStack(Items.STONE, 64));
        t.assertTrue(port.insertItem(0, batch, false).isEmpty() && overflow.getItem(0).getCount() == 8, "Overflow");
        preferred.clearContent();
        t.assertTrue(port.insertItem(0, batch, false).isEmpty() && preferred.getItem(0).getCount() == 8
              && overflow.getItem(0).getCount() == 8, "Cleared priority sink must recover");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void twinRetrieversShareOneStockTargetAndRestore(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var target = barrel(t, pos);
        target.setItem(0, new ItemStack(Items.IRON_INGOT, 6));
        target.setItem(1, new ItemStack(Items.GOLD_INGOT, 12));
        var src = barrel(t, pos.north(2));
        src.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        duct(t, pos.north(), Ducts.ITEM.get());
        for (var side : new Direction[]{Direction.WEST, Direction.EAST}) {
            var at = pos.relative(side);
            duct(t, at.north(), Ducts.ITEM.get());
            var receiver = duct(t, at, Ducts.ITEM.get());
            t.assertTrue(receiver.attach(side.getOpposite(), Ducts.RETRIEVER.toStack())
                  && receiver.attach(side.getOpposite(), only(src.getItem(0))), "Twin receivers");
            for (int i = 0; i < 3; i++) receiver.adjust();
            var saved = receiver.saveWithFullMetadata(level.registryAccess());
            level.setBlockEntity(BlockEntity.loadStatic(at, receiver.getBlockState(), saved, level.registryAccess()));
        }
        t.runAfterDelay(8, () -> {
            t.assertTrue(target.getItem(0).getCount() == 16 && src.getItem(0).getCount() == 54
                  && target.getItem(1).getCount() == 12, "Competing receivers overfilled");
            target.removeItem(0, 7);
            t.runAfterDelay(5, () -> {
                t.assertTrue(target.getItem(0).getCount() == 16 && src.getItem(0).getCount() == 47, "Refill after use");
                t.succeed();
            });
        });
    }

    @GameTest(template = "phase2")
    public static void stockTargetsAlsoLimitExternalPushAtLiquidAndPowerPorts(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var tank = pos.east();
        level.setBlockAndUpdate(tank, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var receiver = duct(t, pos, Ducts.SIGNALUM_FLUID.get());
        t.assertTrue(receiver.attach(Direction.EAST, Ducts.RETRIEVER.toStack()), "Fluid receiver");
        receiver.adjust();
        receiver.adjust();
        var water = new FluidStack(Fluids.WATER, 4000);
        var liquid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.WEST);
        var target = level.getCapability(Capabilities.FluidHandler.BLOCK, tank, Direction.WEST);
        t.assertTrue(liquid.fill(water, FluidAction.EXECUTE) == 1000 && liquid.fill(water, FluidAction.EXECUTE) == 0
              && target.getFluidInTank(0).getAmount() == 1000, "Fluid target exceeded");
        target.drain(225, FluidAction.EXECUTE);
        t.assertTrue(liquid.fill(water, FluidAction.EXECUTE) == 225, "Fluid deficit");
        var end = duct(t, pos.north(), Ducts.ENERGY.get());
        var bank = cube(t, pos.north(2), DataType.INPUT).getEnergyContainer();
        t.assertTrue(end.attach(Direction.NORTH, Ducts.RETRIEVER.toStack()), "Energy receiver");
        end.adjust();
        var e = power(t, pos, Direction.WEST);
        t.assertTrue(e.insertEnergy(10000, Action.EXECUTE) == 9000 && e.insertEnergy(10000, Action.EXECUTE) == 10000
              && bank.getEnergy() == 1000, "Energy target exceeded");
        bank.setEnergy(120);
        t.assertTrue(e.insertEnergy(3000, Action.EXECUTE) == 2120 && bank.getEnergy() == 1000, "Energy deficit");
        t.succeed();
    }

    @GameTest(template = "phase2")
    public static void coversPreserveAllSixFacesWithoutChangingTransfer(GameTestHelper t) {
        var level = t.getLevel();
        var pos = start(t);
        var tile = duct(t, pos, Ducts.ITEM.get());
        var sink = barrel(t, pos.east());
        var stone = dev.mekenthalpy.duct.DuctCover.withMaterial(Blocks.STONE);
        var brick = dev.mekenthalpy.duct.DuctCover.withMaterial(Blocks.BRICKS);
        for (var side : Direction.values()) {
            t.assertTrue(tile.attachCover(side, side == Direction.EAST ? brick : stone), "Attach " + side);
            t.assertTrue(!tile.attachCover(side, stone), "Duplicate cover");
        }
        var port = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.WEST);
        t.assertTrue(port.insertItem(0, new ItemStack(Items.COAL, 16), false).isEmpty()
              && sink.getItem(0).getCount() == 16, "Covers blocked transport");
        t.assertTrue(tile.attach(Direction.EAST, Ducts.DISTRIBUTOR.toStack()), "Cover blocked a pipe component");
        var drops = Block.getDrops(tile.getBlockState(), level, pos, tile, null, new ItemStack(Items.DIAMOND_PICKAXE));
        t.assertTrue(drops.size() == 1 && drops.getFirst().getCount() == 1, "Cover drop count");
        var carried = InnovationEquipmentTest.reload(t, drops.getFirst());
        level.removeBlock(pos, false);
        var placed = duct(t, pos, Ducts.ITEM.get());
        placed.applyComponentsFromItemStack(carried);
        var saved = placed.saveWithFullMetadata(level.registryAccess());
        var loaded = (dev.mekenthalpy.duct.DuctTile) BlockEntity.loadStatic(pos, placed.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(loaded);
        for (var side : Direction.values()) {
            var stack = loaded.detachCover(side);
            t.assertTrue(stack.getCount() == 1 && ItemStack.matches(stack, side == Direction.EAST ? brick : stone)
                  && loaded.detachCover(side).isEmpty(), "Cover persistence " + side);
        }
        t.assertTrue(loaded.detach().is(Ducts.DISTRIBUTOR.get()), "Cover removal affected distributor");
        t.succeed();
    }
}
