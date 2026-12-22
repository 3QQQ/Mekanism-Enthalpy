package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.item.innovation.InnovationItems;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.transit.Transit;
import dev.mekenthalpy.transit.Transit.Device;
import dev.mekenthalpy.transit.TransitTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.RelativeSide;
import mekanism.common.integration.energy.EnergyCompatUtils;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytransitqa")
@PrefixGameTestTemplate(false)
public final class TransitIntegrationTest {
    private static BlockPos origin(GameTestHelper t) { return t.absolutePos(new BlockPos(1, 2, 1)).above(9); }

    private static ServerPlayer owner(GameTestHelper t) {
        var player = t.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setNoGravity(true);
        player.setShiftKeyDown(false);
        return player;
    }

    private static void remove(ServerPlayer p) { p.serverLevel().getServer().getPlayerList().remove(p); }

    private static WorkbenchTile bench(GameTestHelper t, ServerPlayer p, ItemStack part) {
        var pos = origin(t);
        var level = t.getLevel();
        level.setBlockAndUpdate(pos, WorkbenchBlocks.Variant.CHARGER.block().defaultBlockState());
        var tile = (WorkbenchTile) level.getBlockEntity(pos);
        tile.setOwnerUUID(p.getUUID());
        t.assertTrue(MachineUpgrades.installComponent(tile, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack())
              == MachineUpgrades.InstallResult.INSTALLED && MachineUpgrades.installAugment(tile, 0, part)
              == MachineUpgrades.InstallResult.INSTALLED, "Charger specialization");
        return tile;
    }

    private static void tick(WorkbenchTile tile) {
        TileEntityMekanism.tickServer(tile.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }

    @GameTest(template = "phase2", batch = "transitRepair")
    public static void repairBalancesWearFluidAndJoulesAcrossReload(GameTestHelper t) {
        var p = owner(t);
        try {
            var level = t.getLevel();
            var machine = bench(t, p, EnthalpyItems.RECONSTRUCTION_AUGMENT.toStack());
            var conflict = EnthalpyItems.WIRELESS_CHARGING_AUGMENT.toStack();
            t.assertTrue(MachineUpgrades.installAugment(machine, 1, conflict) != MachineUpgrades.InstallResult.INSTALLED
                  && !conflict.isEmpty(), "Mutual exclusion");
            var tool = new ItemStack(Items.IRON_PICKAXE);
            tool.setDamageValue(2);
            tool.set(DataComponents.CUSTOM_NAME, Component.literal("MKE QA"));
            tool.enchant(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                  .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 2);
            var expected = tool.copy();
            expected.setDamageValue(0);
            var pos = machine.getBlockPos();
            var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(machine.getDirection()));
            var fill = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(machine.getDirection()));
            t.assertTrue(input != null && fill != null && input.insertItem(0, tool, false).isEmpty()
                  && !input.insertItem(1, new ItemStack(Items.STONE), false).isEmpty(), "Repair ports");
            machine.energy().setEnergy(1600);
            fill.fill(new FluidStack(ExperienceFluid.SOURCE.get(), 4), FluidAction.EXECUTE);
            tick(machine);
            t.assertTrue(machine.energy().getEnergy() == 1600 && machine.fluid().getFluidAmount() == 4, "Short dose charged");
            fill.fill(new FluidStack(ExperienceFluid.SOURCE.get(), 6), FluidAction.EXECUTE);
            tick(machine);
            var saved = machine.saveWithFullMetadata(level.registryAccess());
            var restored = (WorkbenchTile) BlockEntity.loadStatic(pos, machine.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(restored);
            t.assertTrue(restored.fluid().getFluidAmount() == 5 && restored.energy().getEnergy() == 800
                  && restored.getInventorySlots(null).getFirst().getStack().getDamageValue() == 1, "Mid-repair save");
            tick(restored);
            var out = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.BACK.getDirection(restored.getDirection()));
            t.assertTrue(restored.energy().isEmpty() && restored.fluid().isEmpty()
                  && ItemStack.matches(expected, out.extractItem(0, 1, false)), "Tool components and fee");
            t.succeed();
        } finally { remove(p); }
    }

    @GameTest(template = "phase2", batch = "transitWireless")
    public static void onlyNearbyOwnerReceivesAndSlotsPause(GameTestHelper t) {
        var p = owner(t);
        try {
            var machine = bench(t, p, EnthalpyItems.WIRELESS_CHARGING_AUGMENT.toStack());
            var held = InnovationItems.CAPACITOR.toStack();
            var tablet = MekanismItems.ENERGY_TABLET.asStack();
            p.getInventory().setItem(3, held);
            machine.getInventorySlots(null).getFirst().setStack(tablet);
            machine.energy().setEnergy(5000);
            var center = origin(t).getCenter();
            p.setPos(center.x + 33, center.y, center.z);
            tick(machine);
            t.assertTrue(machine.energy().getEnergy() == 5000, "Out of range");
            p.setPos(center.x + 32, center.y, center.z);
            tick(machine);
            long spent = 5000 - machine.energy().getEnergy();
            t.assertTrue(spent > 0 && EnergyCompatUtils.getStrictEnergyHandler(held).getEnergy(0) == spent
                  && EnergyCompatUtils.getStrictEnergyHandler(tablet).getEnergy(0) == 0, "Wireless accounting " + spent);
            MachineUpgrades.removeAugment(machine, 0);
            machine.energy().setEnergy(2000);
            tick(machine);
            t.assertTrue(EnergyCompatUtils.getStrictEnergyHandler(machine.getInventorySlots(null).getFirst().getStack()).getEnergy(0) > 0,
                  "Slots should resume");
            t.succeed();
        } finally { remove(p); }
    }

    private static TransitTile place(ServerLevel level, BlockPos pos, ServerPlayer p, Device device) {
        var state = device.block().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        device.block().setPlacedBy(level, pos, state, p, device.block().asItem().getDefaultInstance());
        return (TransitTile) level.getBlockEntity(pos);
    }

    private static void fund(TransitTile tile, long joules) {
        tile.insertEnergy(0, joules, Action.EXECUTE);
    }

    private static void step(ServerPlayer p, TransitTile tile) {
        var pos = tile.getBlockPos();
        p.setPos(pos.getX() + 0.5, pos.getY() + 0.125, pos.getZ() + 0.5);
        tile.getBlockState().entityInside(tile.getLevel(), pos, p);
    }

    private static void link(ServerPlayer p, TransitTile tile) {
        var pos = tile.getBlockPos();
        var context = new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
        if (!p.getMainHandItem().getItem().useOn(context).consumesAction()) throw new IllegalStateException("Binding " + pos);
    }

    @GameTest(template = "phase2", batch = "transitMotion")
    public static void chargeImpulseTractionAndShift(GameTestHelper t) {
        var p = owner(t);
        try {
            var level = t.getLevel();
            var pos = origin(t);
            var charge = place(level, pos, p, Device.CHARGE);
            var fe = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.DOWN);
            t.assertTrue(fe != null && fe.receiveEnergy(2000, true) == 2000 && charge.getEnergy(0) == 0
                  && fe.receiveEnergy(2000, false) == 2000, "Charge plate FE");
            var tablet = MekanismItems.ENERGY_TABLET.asStack();
            p.getInventory().setItem(0, tablet);
            step(p, charge);
            step(p, charge);
            t.assertTrue(charge.getEnergy(0) == 1000 && EnergyCompatUtils.getStrictEnergyHandler(tablet).getEnergy(0) == 4000,
                  "Shared plate budget");
            var impulse = place(level, pos, p, Device.LAUNCH);
            fund(impulse, 500);
            p.setDeltaMovement(0, 0, 0);
            step(p, impulse);
            t.assertTrue(p.getDeltaMovement().z < -1 && p.getDeltaMovement().y > 0 && impulse.getEnergy(0) == 0, "Impulse");
            var traction = place(level, pos, p, Device.TRACTION);
            fund(traction, 30);
            var drop = new ItemEntity(level, pos.getX()+0.5, pos.getY()+2, pos.getZ()+0.5, new ItemStack(Items.STONE));
            level.addFreshEntity(drop);
            TransitTile.tick(level, pos, traction.getBlockState(), traction);
            t.assertTrue(drop.getDeltaMovement().y > 0, "Lift");
            p.setShiftKeyDown(true);
            traction.use(p);
            TransitTile.tick(level, pos, traction.getBlockState(), traction);
            t.assertTrue(drop.getDeltaMovement().y < 0, "Pull");
            drop.discard();
            p.setShiftKeyDown(false);
            var shift = place(level, pos, p, Device.SHIFT);
            level.setBlockAndUpdate(pos.north(4).below(), Blocks.STONE.defaultBlockState());
            fund(shift, 1000);
            step(p, shift);
            t.assertTrue(p.blockPosition().equals(pos.north(4)) && shift.getEnergy(0) == 0, "Short shift " + p.blockPosition());
            t.succeed();
        } finally { remove(p); }
    }

    @GameTest(template = "phase2", batch = "transitSignal")
    public static void signalPulseAndReplacementIdentity(GameTestHelper t) {
        var level = t.getLevel();
        var p = owner(t);
        var pos = origin(t);
        var start = place(level, pos, p, Device.REDSTONE);
        var end = place(level, pos.east(6), p, Device.REDSTONE);
        fund(start, 500);
        p.setItemInHand(InteractionHand.MAIN_HAND, Transit.LINK.toStack());
        link(p, end);
        link(p, start);
        var saved = start.saveWithFullMetadata(level.registryAccess());
        var restored = (TransitTile) BlockEntity.loadStatic(pos, start.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(restored);
        step(p, restored);
        p.setPos(pos.getX(), pos.getY()+3, pos.getZ());
        t.assertTrue(level.getBestNeighborSignal(pos.east(5)) == 15 && restored.getEnergy(0) == 400, "Signal");
        t.runAfterDelay(13, () -> {
            try {
                t.assertTrue(level.getBestNeighborSignal(pos.east(5)) == 0, "Pulse did not expire");
                level.removeBlock(pos.east(6), false);
                place(level, pos.east(6), p, Device.REDSTONE);
                step(p, restored);
                t.assertTrue(level.getBestNeighborSignal(pos.east(5)) == 0 && restored.getEnergy(0) == 400, "Replaced target inherited link");
                t.succeed();
            } finally { remove(p); }
        });
    }

    @GameTest(template = "phase2", batch = "transitTeleport")
    public static void pairedPlatesTeleportAcrossDimensions(GameTestHelper t) {
        var p = owner(t);
        try {
            var level = t.getLevel();
            var nether = level.getServer().getLevel(Level.NETHER);
            var pos = origin(t);
            var endPos = new BlockPos(65, 156, 65);
            nether.getChunkAt(endPos);
            var end = place(nether, endPos, p, Device.TELEPORT);
            var start = place(level, pos, p, Device.TELEPORT);
            p.setItemInHand(InteractionHand.MAIN_HAND, Transit.LINK.toStack());
            p.teleportTo(nether, 65.5, 156.125, 66.5, 0, 0);
            link(p, end);
            p.teleportTo(level, pos.getX()+0.5, pos.getY()+2, pos.getZ()+0.5, 0, 0);
            link(p, start);
            fund(start, 40000);
            step(p, start);
            t.assertTrue(p.level() == nether && p.blockPosition().equals(endPos) && start.getEnergy(0) == 8000,
                  "Cross-dimension travel " + p.level().dimension() + " " + start.getEnergy(0));
            nether.removeBlock(endPos, false);
            t.succeed();
        } finally { remove(p); }
    }

    private static void chooseAndBoard(ServerPlayer p, TransitTile tile) {
        p.setShiftKeyDown(false);
        tile.use(p);
        p.setShiftKeyDown(true);
        tile.use(p);
        p.setShiftKeyDown(false);
    }

    @GameTest(template = "phase2", batch = "transitStation", timeoutTicks = 120)
    public static void stationRejectsObstructionAndCutBeforeMixedTrip(GameTestHelper t) {
        var level = t.getLevel();
        var p = owner(t);
        var pos = origin(t);
        var start = place(level, pos, p, Device.STATION);
        place(level, pos.east(4), p, Device.STATION);
        level.setBlockAndUpdate(pos.east(), Transit.PIPE.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(2), Transit.EXPRESS.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(3), Transit.EXPRESS.get().defaultBlockState());
        p.setPos(pos.getX()+0.5, pos.getY()+1, pos.getZ()+0.5);
        fund(start, 10000);
        level.setBlockAndUpdate(pos.east(4).above(), Blocks.STONE.defaultBlockState());
        chooseAndBoard(p, start);
        level.removeBlock(pos.east(4).above(), false);
        t.runAfterDelay(12, () -> {
            t.assertTrue(start.getEnergy(0) == 10000 && p.blockPosition().equals(pos.above()), "Obstructed stop");
            chooseAndBoard(p, start);
            level.removeBlock(pos.east(2), false);
            t.runAfterDelay(12, () -> {
                t.assertTrue(start.getEnergy(0) == 10000 && p.blockPosition().equals(pos.above()), "Line cut");
                level.setBlockAndUpdate(pos.east(2), Transit.EXPRESS.get().defaultBlockState());
                chooseAndBoard(p, start);
                t.runAfterDelay(8, () -> t.assertTrue(start.getEnergy(0) == 10000, "Arrived early"));
                t.runAfterDelay(12, () -> {
                    try {
                        t.assertTrue(start.getEnergy(0) == 8700 && p.blockPosition().equals(pos.east(4).above()),
                              "Mixed route " + p.blockPosition() + " " + start.getEnergy(0));
                        t.succeed();
                    } finally { remove(p); }
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "transitRecipes")
    public static void allRoutesHaveSurvivalRecipes(GameTestHelper t) {
        for (String id : new String[]{"viaduct", "express_viaduct", "viaduct_station", "plate_link", "signal_plate",
              "impulse_plate", "shift_plate", "teleport_plate", "charge_plate", "traction_plate",
              "reconstruction_augment", "wireless_charging_augment"}) {
            var recipe = t.getLevel().getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:" + id)).orElseThrow();
            t.assertTrue(!recipe.value().isIncomplete(), "Missing ingredient: " + id);
        }
        t.succeed();
    }
    @GameTest(template = "phase2", batch = "transitOwnership")
    public static void wirelessExcludesVisitorsAndRefundsNearlyFullDevice(GameTestHelper t) {
        var p = owner(t);
        var guest = owner(t);
        try {
            t.assertTrue(!p.getUUID().equals(guest.getUUID()), "Need two independent players");
            var station = bench(t, p, EnthalpyItems.WIRELESS_CHARGING_AUGMENT.toStack());
            var center = origin(t).getCenter();
            p.setPos(center.x + 2, center.y, center.z);
            guest.setPos(center.x, center.y + 1, center.z);
            var other = MekanismItems.ENERGY_TABLET.asStack();
            var own = MekanismItems.ENERGY_TABLET.asStack();
            var excluded = InnovationItems.DRILL.toStack();
            var cell = EnergyCompatUtils.getStrictEnergyHandler(own);
            long missing = cell.insertEnergy(cell.getMaxEnergy(0) - 17, Action.EXECUTE);
            if (missing != 0) cell.setEnergy(0, cell.getMaxEnergy(0) - 17);
            t.assertTrue(EnergyCompatUtils.getStrictEnergyHandler(own).getNeededEnergy(0) == 17,
                  "Precharge incomplete: " + missing + " left, " + cell.getNeededEnergy(0) + " needed");
            p.getInventory().setItem(0, excluded);
            p.getInventory().setItem(1, own);
            guest.getInventory().setItem(0, other);
            station.energy().setEnergy(30000);
            tick(station);
            tick(station);
            t.assertTrue(station.energy().getEnergy() == 29983 && EnergyCompatUtils.getStrictEnergyHandler(own).getNeededEnergy(0) == 0
                  && EnergyCompatUtils.getStrictEnergyHandler(other).getEnergy(0) == 0
                  && EnergyCompatUtils.getStrictEnergyHandler(excluded).getEnergy(0) == 0, "Owner, item tag or debit mismatch: " + station.energy().getEnergy() + ", "
                  + EnergyCompatUtils.getStrictEnergyHandler(own).getNeededEnergy(0) + " needed, guest "
                  + EnergyCompatUtils.getStrictEnergyHandler(other).getEnergy(0) + ", drill "
                  + EnergyCompatUtils.getStrictEnergyHandler(excluded).getEnergy(0));
            t.succeed();
        } finally {
            remove(guest);
            remove(p);
        }
    }

    @GameTest(template = "phase2", batch = "transitRouting")
    public static void expressPathWinsAndOrdinaryBranchCanBeChosen(GameTestHelper t) {
        var level = t.getLevel();
        var pos = origin(t);
        var p = owner(t);
        var station = place(level, pos, p, Device.STATION);
        place(level, pos.east(5), p, Device.STATION);
        place(level, pos.south(3), p, Device.STATION);
        for (int i = 1; i <= 4; i++) level.setBlockAndUpdate(pos.east(i), Transit.EXPRESS.get().defaultBlockState());
        for (int i = 1; i <= 2; i++) level.setBlockAndUpdate(pos.south(i), Transit.PIPE.get().defaultBlockState());
        fund(station, 5000);
        p.setPos(pos.getX()+0.5, pos.getY()+1, pos.getZ()+0.5);
        chooseAndBoard(p, station);
        t.runAfterDelay(10, () -> {
            t.assertTrue(p.blockPosition().equals(pos.east(5).above()) && station.getEnergy(0) == 3600, "Travel-time sorting");
            p.setPos(pos.getX()+0.5, pos.getY()+1, pos.getZ()+0.5);
            chooseAndBoard(p, station);
            t.runAfterDelay(14, () -> {
                try {
                    t.assertTrue(p.blockPosition().equals(pos.south(3).above()) && station.getEnergy(0) == 2400,
                          "Cycling to the regular line failed");
                    t.succeed();
                } finally { remove(p); }
            });
        });
    }
}
