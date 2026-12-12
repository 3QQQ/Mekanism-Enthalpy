package dev.mekenthalpy.tests;

import cofh.thermal.dynamics.api.helper.GridHelper;
import cofh.thermal.dynamics.grid.fluid.FluidGrid;
import dev.mekenthalpy.Enthalpy;
import mekanism.common.tile.TileEntityFluidTank;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DynamicsFluidMergeGameTest {
    private static final ResourceLocation DUCT = ResourceLocation.tryParse("thermal:fluid_duct");
    private static final ResourceLocation MEK_TANK = ResourceLocation.tryParse("mekanism:basic_fluid_tank");
    private static final ResourceLocation THERMAL_CELL = ResourceLocation.tryParse("thermal:fluid_cell");
    private static final BlockPos DONOR_TANK = new BlockPos(0, 1, 2);
    private static final BlockPos DONOR_DUCT = new BlockPos(1, 1, 2);
    private static final BlockPos BRIDGE = new BlockPos(2, 1, 2);
    private static final BlockPos KEEPER_DUCT = new BlockPos(3, 1, 2);
    private static final BlockPos RECEIVER_CELL = new BlockPos(5, 1, 2);

    @GameTest(template = "fluid_merge", timeoutTicks = 235)
    public static void anEmptyKeeperRetainsTheSmallerGridsLavaAndTag(GameTestHelper test) {
        var source = (TileEntityFluidTank) CrossSmelterGameTest.place(test, DONOR_TANK, MEK_TANK);
        var donorDuct = buildGrids(test);
        var receiver = CrossSmelterGameTest.place(test, RECEIVER_CELL, THERMAL_CELL);
        var donor = gridAt(test, DONOR_DUCT);
        var keeper = gridAt(test, KEEPER_DUCT);
        var charged = tagged(Fluids.LAVA, 3_200);
        test.assertTrue(donor != keeper && keeper.getFluid().isEmpty() && keeper.getNodes().size() > donor.getNodes().size() + 1,
                "Two independent grids must exist, with an empty strictly larger survivor");
        attachServo(donorDuct);
        var tank = source.getFluidTanks(null).get(0);
        tank.setStack(charged.copy());

        boolean[] bridged = {false};
        test.onEachTick(() -> {
            if (bridged[0] || donor.getFluidAmount() < charged.getAmount()) {
                return;
            }
            bridged[0] = true;
            test.assertTrue(tank.isEmpty() && keeper.getFluid().isEmpty() && cellFluid(receiver).isEmpty()
                            && same(donor.getFluid(), charged), "Before joining, all 3,200 mB and their tag must be physically in the donor duct");
            CrossSmelterGameTest.place(test, BRIDGE, DUCT);
            var combined = gridAt(test, DONOR_DUCT);
            test.assertTrue(combined == keeper && combined == gridAt(test, KEEPER_DUCT), "The larger empty grid has to absorb the fluid donor");
            test.assertTrue(same(combined.getFluid(), charged) && tank.isEmpty() && cellFluid(receiver).isEmpty(),
                    "Immediately after joining, the one grid must contain all 3,200 mB of tagged lava");
            enableThermalInput(receiver);
            test.runAfterDelay(13, () -> {
                test.assertTrue(combined.getFluid().isEmpty() && tank.isEmpty() && same(cellFluid(receiver), charged),
                        "The receiver must end up with exactly 3,200 mB of lava and its original tag");
                System.out.println("MKE_DYNAMICS_LAVA source=3200 pre_merge_grid=3200 post_merge_grid=3200 receiver=3200");
                test.succeed();
            });
        });
    }

    @GameTest(template = "fluid_merge")
    public static void twoCompatibleWetGridsKeepTheSum(GameTestHelper test) {
        buildGrids(test);
        var left = gridAt(test, DONOR_DUCT);
        var right = gridAt(test, KEEPER_DUCT);
        left.setFluid(tagged(Fluids.WATER, 1_100));
        right.setFluid(tagged(Fluids.WATER, 700));
        CrossSmelterGameTest.place(test, BRIDGE, DUCT);
        var combined = gridAt(test, DONOR_DUCT);
        test.assertTrue(combined == right && same(combined.getFluid(), tagged(Fluids.WATER, 1_800)),
                "Joining compatible grids must preserve the sum and original tag");
        test.succeed();
    }

    @GameTest(template = "fluid_merge")
    public static void incompatibleFluidsStayInSeparateGrids(GameTestHelper test) {
        buildGrids(test);
        var water = new FluidStack(Fluids.WATER, 1_100);
        var lava = new FluidStack(Fluids.LAVA, 700);
        gridAt(test, DONOR_DUCT).setFluid(water);
        gridAt(test, KEEPER_DUCT).setFluid(lava);
        CrossSmelterGameTest.place(test, BRIDGE, DUCT);
        var left = gridAt(test, DONOR_DUCT);
        var right = gridAt(test, KEEPER_DUCT);
        test.assertTrue(left != right && same(left.getFluid(), water) && same(right.getFluid(), lava),
                "Joining neighboring incompatible grids must leave their fluids separate and intact");
        test.succeed();
    }

    private static BlockEntity buildGrids(GameTestHelper test) {
        var donor = CrossSmelterGameTest.place(test, DONOR_DUCT, DUCT);
        CrossSmelterGameTest.place(test, KEEPER_DUCT, DUCT);
        CrossSmelterGameTest.place(test, new BlockPos(4, 1, 2), DUCT);
        CrossSmelterGameTest.place(test, new BlockPos(3, 1, 1), DUCT);
        CrossSmelterGameTest.place(test, new BlockPos(3, 1, 3), DUCT);
        return donor;
    }

    private static FluidGrid gridAt(GameTestHelper test, BlockPos relative) {
        var duct = GridHelper.getGridHost(test.getBlockEntity(relative));
        if (duct != null && duct.getGrid() instanceof FluidGrid grid) {
            return grid;
        }
        throw new IllegalStateException("No Dynamics fluid grid at " + relative);
    }

    private static void attachServo(BlockEntity duct) {
        var saved = duct.saveWithoutMetadata();
        var servo = new CompoundTag();
        servo.putString("Type", "servo");
        servo.putInt("Amount", 50);
        saved.put("Attachment4", servo);
        duct.load(saved);
        duct.setChanged();
    }

    private static void enableThermalInput(BlockEntity receiver) {
        var saved = receiver.saveWithoutMetadata();
        saved.putByteArray("Sides", new byte[]{0, 0, 0, 0, 1, 0});
        var transfer = new CompoundTag();
        transfer.putBoolean("XferIn", true);
        transfer.putBoolean("XferOut", false);
        saved.put("Xfer", transfer);
        receiver.load(saved);
        receiver.setChanged();
    }

    private static FluidStack cellFluid(BlockEntity receiver) {
        return receiver.getCapability(ForgeCapabilities.FLUID_HANDLER).orElseThrow(IllegalStateException::new).getFluidInTank(0);
    }

    private static FluidStack tagged(Fluid fluid, int amount) {
        var stack = new FluidStack(fluid, amount);
        stack.getOrCreateTag().putString("mke_merge_probe", "retained");
        return stack;
    }

    private static boolean same(FluidStack found, FluidStack expected) {
        return found.isFluidEqual(expected) && found.getAmount() == expected.getAmount();
    }
}
