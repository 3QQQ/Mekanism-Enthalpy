package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import mekanism.api.Upgrade;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MekHighSpeedGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void nativeBoostHonoursActualEnergyInputsAndOutputSpace(GameTestHelper test) {
        var tile = (TileEntityProgressMachine<?>) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.ENERGIZED_SMELTER);
        var energy = CrossSmelterGameTest.mekEnergy(tile);
        var parts = accelerate(test, tile);
        var input = tile.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow();
        var output = tile.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow();
        input.setStack(new ItemStack(Items.RAW_IRON, 64));
        var unit = energy.getEnergyPerTick().copy();
        int operations = parts.processing().operations(1);
        test.assertTrue(operations >= 2 && tile.getTicksRequired() == 1, "Native recipe must enter multi-batch mode, rate " + operations);
        energy.setEnergy(unit.multiply(operations * 2L + 1));
        test.runAfterDelay(5, () -> {
            int expected = operations * 2 + 1;
            test.assertTrue(input.getCount() == 64 - expected && output.getCount() == expected && energy.getEnergy().isZero(),
                    "Enough power for two full ticks and one operation. Got " + output.getCount() + " with " + energy.getEnergy() + " left");
            output.setStack(new ItemStack(Items.IRON_INGOT, 63));
            energy.setEnergy(unit.multiply(operations));
        });
        test.runAfterDelay(9, () -> {
            test.assertTrue(output.getCount() == 64 && energy.getEnergy().equals(unit.multiply(operations - 1)),
                    "A nearly full output accepts and charges one batch");
            input.setStack(new ItemStack(Items.RAW_IRON));
            output.setStack(ItemStack.EMPTY);
        });
        test.runAfterDelay(13, () -> {
            test.assertTrue(output.getCount() == 1 && input.isEmpty() && energy.getEnergy().equals(unit.multiply(operations - 2)),
                    "One remaining ingredient never pays for a full tick");
            System.out.println("MKE_MEASURED_SPEED operations=" + operations + " unit_j=" + unit + " paid_batches=" + (operations * 2 + 3));
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 70)
    public static void nineNativeLanesReachTheirMeasuredOneTickRate(GameTestHelper test) {
        var factory = (TileEntityFactory<?>) CrossSmelterGameTest.place(test, POS,
                ResourceLocation.fromNamespaceAndPath("mekanism", "ultimate_smelting_factory"));
        var parts = accelerate(test, factory);
        var energy = factory.getEnergyContainer();
        int ops = parts.processing().operations(1);
        var inputs = factory.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).toList();
        var outputs = factory.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
        inputs.forEach(slot -> slot.setStack(new ItemStack(Items.RAW_IRON, 64)));
        var perTick = energy.getEnergyPerTick().multiply(ops * (long) inputs.size());
        energy.setEnergy(perTick.multiply(5));
        test.runAfterDelay(2, () -> {
            int before = outputs.stream().mapToInt(slot -> slot.getCount()).sum();
            var charge = energy.getEnergy().copy();
            test.runAfterDelay(1, () -> {
                int produced = outputs.stream().mapToInt(slot -> slot.getCount()).sum() - before;
                test.assertTrue(ops > 1 && inputs.size() == 9 && produced == 9 * ops
                                && charge.subtract(energy.getEnergy()).equals(perTick),
                        "Nine lanes in one real server tick, expected " + (ops * 9) + " got " + produced + " paid " + charge.subtract(energy.getEnergy()));
                System.out.println("MKE_MEASURED_FACTORY lanes=9 produced_per_tick=" + produced + " paid_j=" + perTick);
                test.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 260)
    public static void changingComponentsWhilePaidHoldsTheRunningSpeedAcrossReload(GameTestHelper test) {
        var machine = (TileEntityProgressMachine<?>) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.ENERGIZED_SMELTER);
        var parts = MachineParts.get(machine);
        var energy = CrossSmelterGameTest.mekEnergy(machine);
        int nativeTicks = machine.getTicksRequired();
        var unit = energy.getEnergyPerTick().copy();
        energy.setEnergy(unit.multiply(nativeTicks));
        machine.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(Items.RAW_IRON));
        test.runAfterDelay(13, () -> {
            test.assertTrue(machine.getOperatingTicks() > 0 && parts.install(0, MekThermalPart.ANTIMATTER.stack()), "Add component mid-batch");
            test.assertTrue(machine.getTicksRequired() == nativeTicks && energy.getEnergyPerTick().equals(unit), "Preserve the paid batch");
            var restored = (TileEntityProgressMachine<?>) CrossSmelterGameTest.readRegion(test, machine);
            test.getLevel().setBlockEntity(restored);
            test.assertTrue(restored.getTicksRequired() == nativeTicks, "The saved work must not change speed when reloaded");
            test.runAfterDelay(nativeTicks, () -> {
                var out = restored.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).findFirst().orElseThrow();
                test.assertTrue(out.getCount() == 1 && CrossSmelterGameTest.mekEnergy(restored).getEnergy().isZero()
                                && restored.getTicksRequired() == (nativeTicks + 5) / 6,
                        "Finish the old recipe once, then apply the new speed");
                test.succeed();
            });
        });
    }

    private static MachineParts accelerate(GameTestHelper test, TileEntityMekanism tile) {
        var parts = MachineParts.get(tile);
        tile.getComponent().addUpgrades(Upgrade.SPEED, Upgrade.SPEED.getMax());
        tile.getComponent().addUpgrades(Upgrade.ENERGY, Upgrade.ENERGY.getMax());
        var nativeEnergy = CrossSmelterGameTest.mekEnergy(tile).getEnergyPerTick().copy();
        test.assertTrue(parts.install(0, MekThermalPart.ANTIMATTER.stack()), "Install tier five");
        for (int i = 1; i <= 4; i++) {
            test.assertTrue(parts.install(i, MekThermalPart.SPEED.stack()), "Install Thermal speed " + i);
        }
        test.assertTrue(!parts.install(5, MekThermalPart.SPEED.stack()), "No fifth speed augment");
        test.assertTrue(CrossSmelterGameTest.mekEnergy(tile).getEnergyPerTick().equals(nativeEnergy.multiply(20 * Math.pow(1.1, 4))),
                "Price one accelerated batch at the stock twenty ticks, each speed augment costing ten percent");
        return parts;
    }
}
