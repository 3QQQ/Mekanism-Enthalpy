package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.RelativeSide;
import mekanism.common.integration.energy.EnergyCompatUtils;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.prefab.TileEntityConfigurableMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class WorkbenchDeviceTest {
    @GameTest(template = "phase2", batch = "benchNineCharges", timeoutTicks = 90)
    public static void oneMeasuredTickChargesNineItemsIncludingANativeMekTablet(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 206);
        var bench = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.CHARGER.block());
        var slots = bench.getInventorySlots(null);
        test.assertTrue(slots.size() == 9, "The bench must provide nine charging slots");
        for (int i = 0; i < slots.size(); i++) {
            slots.get(i).setStack(i == 8 ? MekanismItems.ENERGY_TABLET.asStack() : InnovationItems.DRILL.toStack());
        }
        bench.energy().setEnergy(3_600);
        test.runAfterDelay(1, () -> {
            boolean evenlyCharged = slots.subList(0, 8).stream().allMatch(slot -> fe(slot.getStack()) == 160);
            var tablet = EnergyCompatUtils.getStrictEnergyHandler(slots.getLast().getStack());
            test.assertTrue(evenlyCharged && tablet != null && tablet.getEnergy(0) == 400 && bench.energy().getEnergy() == 0,
                    "One real tick must spend 9x400 J and preserve the native energy conversion");
            test.assertTrue(bench.energyUsed() == 3_600, "The energy tab must report all nine actual payments");
            var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.SOUTH);
            test.assertTrue(output != null && output.extractItem(0, 1, false).isEmpty(),
                    "An incomplete item cannot be extracted by normal automation when power runs out");
            test.runAfterDelay(1, () -> {
                test.assertTrue(bench.energyUsed() == 0, "The idle energy tab must clear the previous tick's usage");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "benchNativeLines", timeoutTicks = 180)
    public static void aCableFinishesOneItemAndTheTransporterOnlyExportsItAfterFullCharge(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 216);
        var bench = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.CHARGER.block());
        var drill = InnovationItems.DRILL.toStack();
        var cell = drill.getCapability(Capabilities.EnergyStorage.ITEM);
        int full = cell.getMaxEnergyStored();
        int need = full - 80;
        while (need > 0) {
            int moved = cell.receiveEnergy(need, false);
            test.assertTrue(moved > 0, "The drill must accept the fixture precharge");
            need -= moved;
        }
        bench.getInventorySlots(null).getFirst().setStack(drill);
        level.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
        level.setBlockAndUpdate(pos.south(2), Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) level.getBlockEntity(pos.south(2));
        test.runAfterDelay(25, () -> {
            test.assertTrue(chest.isEmpty() && fe(bench.getInventorySlots(null).getFirst().getStack()) == full - 80,
                    "The actual transporter must leave the item staged until charging completes");
            var cubePos = pos.below(2);
            level.setBlockAndUpdate(cubePos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
            var cube = (TileEntityEnergyCube) level.getBlockEntity(cubePos);
            config(cube, TransmissionType.ENERGY, Direction.UP, DataType.OUTPUT);
            cube.getConfig().getConfig(TransmissionType.ENERGY).setEjecting(true);
            cube.getEnergyContainer().setEnergy(200);
            level.setBlockAndUpdate(pos.below(), MekanismBlocks.BASIC_UNIVERSAL_CABLE.get().defaultBlockState());
            test.runAfterDelay(100, () -> {
                ItemStack received = ItemStack.EMPTY;
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    if (!chest.getItem(slot).isEmpty()) {
                        received = chest.getItem(slot);
                        break;
                    }
                }
                test.assertTrue(received.is(InnovationItems.DRILL.get()) && received.getCount() == 1 && fe(received) == full
                                && cube.getEnergyContainer().getEnergy() == 0 && bench.energy().getEnergy() == 0
                                && bench.getInventorySlots(null).getFirst().isEmpty(),
                        "200 J must traverse the native cable, become 80 FE, and leave with one fully charged drill");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "tinkerRefill", timeoutTicks = 140)
    public static void aWorkbenchRefillsARealPotionToolFromAMechanicalPipeWithoutMixing(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 226);
        var workbench = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.TINKER.block());
        var side = RelativeSide.LEFT.getDirection(workbench.getDirection());
        var source = (BufferTile) place(level, pos.relative(side, 2), BufferBlocks.Variant.FLUIDS.block());
        var potion = new PotionContents(Potions.SWIFTNESS);
        source.tank(0).setStack(PotionFluid.dose(potion, 257));
        config(source, TransmissionType.FLUID, side.getOpposite(), DataType.OUTPUT_1);
        source.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        var tool = InnovationItems.INFUSER.toStack();
        workbench.getInventorySlots(null).getFirst().setStack(tool);
        workbench.energy().setEnergy(200);
        level.setBlockAndUpdate(pos.relative(side), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        test.runAfterDelay(42, () -> {
            var held = workbench.getInventorySlots(null).getFirst().getStack();
            test.assertTrue(potionVolume(held) == 257 && fe(held) == 80 && source.tank(0).isEmpty() && workbench.fluid().isEmpty(),
                    "The native line must move all 257 mB through the bench and charge exactly 80 FE");
            var fresh = PotionFluid.dose(new PotionContents(Potions.FIRE_RESISTANCE), 250);
            workbench.fluid().setStack(fresh);
            test.runAfterDelay(12, () -> {
                test.assertTrue(potionVolume(held) == 257 && workbench.fluid().getFluidAmount() == 250
                                && PotionFluid.contents(workbench.fluid().getFluid()).equals(new PotionContents(Potions.FIRE_RESISTANCE)),
                        "An incompatible mixture must stay in the bench without overwriting the tool");
                workbench.getInventorySlots(null).getFirst().setStack(InnovationItems.RESERVOIR.toStack());
                workbench.fluid().setStack(new FluidStack(Fluids.WATER, 1_000));
                test.runAfterDelay(1, () -> {
                    var reservoir = workbench.getInventorySlots(null).getFirst().getStack().getCapability(Capabilities.FluidHandler.ITEM);
                    test.assertTrue(reservoir != null && reservoir.getFluidInTank(0).is(Fluids.WATER)
                                    && reservoir.getFluidInTank(0).getAmount() == 1_000 && workbench.fluid().isEmpty(),
                            "Standard NeoForge fluid containers must receive exactly the same staged amount");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "tinkerRefill", timeoutTicks = 115)
    public static void aMechanicalPipeRefillsExperienceCrystalInWholePoints(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 246);
        var workbench = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.TINKER.block());
        var side = RelativeSide.LEFT.getDirection(workbench.getDirection());
        var source = (BufferTile) place(level, pos.relative(side, 2), BufferBlocks.Variant.FLUIDS.block());
        var experience = new FluidStack(ExperienceFluid.SOURCE.get(), 107);
        source.tank(0).setStack(experience);
        config(source, TransmissionType.FLUID, side.getOpposite(), DataType.OUTPUT_1);
        source.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        workbench.getInventorySlots(null).getFirst().setStack(PortableEquipment.EXPERIENCE_CRYSTAL.toStack());
        level.setBlockAndUpdate(pos.relative(side), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        test.runAfterDelay(42, () -> {
            var held = workbench.getInventorySlots(null).getFirst().getStack();
            var crystal = held.getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(crystal != null && crystal.getTankCapacity(0) == 200_000 && source.tank(0).isEmpty()
                            && FluidStack.matches(workbench.fluid().getFluid(), experience.copyWithAmount(7))
                            && FluidStack.matches(crystal.getFluidInTank(0), experience.copyWithAmount(100))
                            && crystal.fill(new FluidStack(Fluids.WATER, 20), FluidAction.EXECUTE) == 0,
                    "The real pipe must supply five experience points and keep the exact sub-point remainder at the bench");
            var tankPos = pos.relative(side.getOpposite(), 2);
            level.setBlockAndUpdate(tankPos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, tankPos, Direction.UP);
            test.assertTrue(tank != null && FluidUtil.tryFluidTransfer(tank, crystal, 39, false).getAmount() == 20
                            && tank.getFluidInTank(0).isEmpty() && crystal.getFluidInTank(0).getAmount() == 100,
                    "Simulation must remain read only and recognize the 20 mB dose");
            test.assertTrue(FluidStack.matches(FluidUtil.tryFluidTransfer(tank, crystal, 39, true), experience.copyWithAmount(20))
                            && FluidStack.matches(tank.getFluidInTank(0), experience.copyWithAmount(20))
                            && crystal.getFluidInTank(0).getAmount() == 80 && workbench.fluid().getFluidAmount() == 7,
                    "Fluid transfer to a real Mekanism tank must conserve all 107 mB");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "tinkerPortableParts")
    public static void portablePartRemovalIsTransactionalAndReturnsThePhysicalComponent(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 236);
        var tile = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.TINKER.block());
        var player = InnovationEquipmentTest.player(test);
        try {
            var menu = open(player, pos, tile);
            var slots = tile.getInventorySlots(null);
            slots.getFirst().setStack(InnovationItems.RESERVOIR.toStack());
            slots.getLast().setStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            test.assertTrue(!menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT) && slots.getLast().getCount() == 1,
                    "Charging mode cannot edit parts");
            menu.clickMenuButton(player, WorkbenchMenu.MODE);
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT);
            var tank = slots.getFirst().getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(slots.getLast().isEmpty() && tank.getTankCapacity(0) == 64_000
                            && tank.fill(new FluidStack(Fluids.WATER, 50_000), FluidAction.EXECUTE) == 50_000,
                    "Installing must use one original part and give a genuinely larger tank");
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_COMPONENT);
            test.assertTrue(slots.getLast().isEmpty() && tank.getFluidInTank(0).getAmount() == 50_000
                            && tile.installedPart(-1).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()),
                    "Removing an over-capacity part must retain all liquid and the installed part");
            tank.drain(20_000, FluidAction.EXECUTE);
            menu.clickMenuButton(player, WorkbenchMenu.REMOVE_COMPONENT);
            var shrunk = slots.getFirst().getStack().getCapability(Capabilities.FluidHandler.ITEM);
            test.assertTrue(shrunk.getTankCapacity(0) == 32_000 && shrunk.getFluidInTank(0).getAmount() == 30_000
                            && slots.getLast().getCount() == 1 && slots.getLast().getStack().is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get()),
                    "A safe removal must return the one item and preserve the remaining fluid");
            test.assertTrue(level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH) == null,
                    "The real workpiece inventory must be a manual path");
            test.succeed();
        } finally {
            remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "tinkerCarriedMachine")
    public static void aPreparedMachineReadsItsWorkbenchPartsWhenPlacedAfterDiskReload(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 246);
        var tile = (WorkbenchTile) place(level, pos, WorkbenchBlocks.Variant.TINKER.block());
        var player = InnovationEquipmentTest.player(test);
        try {
            var menu = open(player, pos, tile);
            var slots = tile.getInventorySlots(null);
            slots.getFirst().setStack(new ItemStack(FluidTransposerBlocks.Variant.MACHINE.block()));
            menu.clickMenuButton(player, WorkbenchMenu.MODE);
            slots.getLast().setStack(EnthalpyItems.METERED_INFUSION_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            test.assertTrue(slots.getLast().getCount() == 1 && tile.installedPart(0).isEmpty(),
                    "The item route must enforce the same component requirement as a placed machine");
            slots.getLast().setStack(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_COMPONENT);
            slots.getLast().setStack(EnthalpyItems.METERED_INFUSION_AUGMENT.toStack());
            menu.clickMenuButton(player, WorkbenchMenu.INSTALL_SOCKET);
            var saved = (WorkbenchTile) BlockEntity.loadStatic(pos, tile.getBlockState(), tile.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            level.setBlockEntity(saved);
            test.assertTrue(saved.augmentMode() && saved.installedPart(-1).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                            && saved.installedPart(0).is(EnthalpyItems.METERED_INFUSION_AUGMENT.get())
                            && saved.getInventorySlots(null).getLast().isEmpty(),
                    "Both committed parts, the workbench mode, and the empty staging slot must read back");
            var machinePos = pos.east(2);
            level.setBlockAndUpdate(machinePos.below(), Blocks.STONE.defaultBlockState());
            var storedItem = saved.getInventorySlots(null).getFirst().getStack().copy();
            saved.getInventorySlots(null).getFirst().setStack(ItemStack.EMPTY);
            player.setItemInHand(InteractionHand.MAIN_HAND, storedItem);
            var hit = new BlockHitResult(Vec3.atCenterOf(machinePos.below()).add(0, .49, 0), Direction.UP, machinePos.below(), false);
            test.assertTrue(((BlockItem) storedItem.getItem()).place(new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit))).consumesAction(),
                    "The machine item must place through the native block item path");
            var placed = (FluidTransposerTile) level.getBlockEntity(machinePos);
            test.assertTrue(MachineUpgrades.component(placed).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                            && MachineUpgrades.augment(placed, 0).is(EnthalpyItems.METERED_INFUSION_AUGMENT.get()) && storedItem.isEmpty(),
                    "Placement of the one item must materialize both upgrades exactly once");
            test.succeed();
        } finally {
            remove(player);
        }
    }

    private static WorkbenchMenu open(ServerPlayer player, BlockPos pos, WorkbenchTile tile) {
        player.setPos(Vec3.atBottomCenterOf(pos.south()));
        var menu = new WorkbenchMenu(27, player.getInventory(), tile);
        player.containerMenu = menu;
        return menu;
    }

    private static void remove(ServerPlayer player) {
        player.closeContainer();
        player.getServer().getPlayerList().remove(player);
    }

    private static int potionVolume(ItemStack stack) {
        return stack.getCapability(Capabilities.FluidHandler.ITEM).getFluidInTank(0).getAmount();
    }

    private static int fe(ItemStack stack) {
        return stack.getCapability(Capabilities.EnergyStorage.ITEM).getEnergyStored();
    }

    private static void config(TileEntityConfigurableMachine tile, TransmissionType type, Direction direction, DataType dataType) {
        var side = RelativeSide.fromDirections(tile.getDirection(), direction);
        tile.getConfig().getConfig(type).setDataType(dataType, side);
        tile.getConfig().sideChanged(type, side);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var at = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(at);
        return new BlockPos(chunk.getMinBlockX() + 7, at.getY() + height, chunk.getMinBlockZ() + 8);
    }

    private static BlockEntity place(ServerLevel world, BlockPos pos, Block block) {
        world.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return world.getBlockEntity(pos);
    }
}
