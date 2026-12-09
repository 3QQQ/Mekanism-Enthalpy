package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import mekanism.api.RelativeSide;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class GeneratorAugmentIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final String BURN = "mekenthalpy_combustion_burn";

    @GameTest(template = "phase2", batch = "reactionChamber", timeoutTicks = 625)
    public static void reactionChamberSpeedsCoalAndPreservesThePaidBudgetAcrossNativeExport(GameTestHelper test) {
        for (var variant : Variant.values()) {
            test.setBlock(MACHINE, variant.block());
            CombustionDynamoTile entry = test.getBlockEntity(MACHINE);
            test.assertTrue(MachineUpgrades.installComponent(entry, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                            && MachineUpgrades.installAugment(entry, 0, EnthalpyItems.REACTION_CHAMBER_AUGMENT.toStack()) == InstallResult.INSTALLED,
                    "The data-defined chamber must install on the actual generator variant " + variant);
        }
        test.setBlock(MACHINE, Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:reaction_chamber_augment")).isPresent()
                        && MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.REACTION_CHAMBER_AUGMENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.stats(dynamo).generatorExportRate(128) == 128,
                "The chamber must affect fuel production while the original automatic export still follows its own rule");
        long capacity = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(capacity - 79);
        var fuel = dynamo.getInventorySlots(null).getFirst();
        fuel.setStack(new ItemStack(Items.COAL, 2));
        test.runAfterDelay(7, () -> {
            test.assertTrue(fuel.getCount() == 2 && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == capacity - 79,
                    "The full 80 J of increased generation must fit before any coal is consumed");
            dynamo.energy().setEnergy(capacity - 80);
            test.runAfterDelay(7, () -> {
                var paid = burn(test, dynamo);
                test.assertTrue(fuel.getCount() == 1 && paid.getInt("rate") == 80 && paid.getInt("duration") == 90
                                && paid.getInt("remaining") == 89 && dynamo.energy().getEnergy() == capacity,
                        "A real ignition must reserve 7,200 J and deliver its first 80 J to the buffer");
                var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
                test.assertTrue(burn(test, restored).equals(paid)
                                && MachineUpgrades.removeAugment(restored, 0).is(EnthalpyItems.REACTION_CHAMBER_AUGMENT.get()),
                        "Read the actual saved paid batch and remove only the installed chamber");
                var receiver = CombustionDynamoIntegrationTest.attachEnergyCube(test, restored);
                test.runAfterDelay(575, () -> {
                    test.assertTrue(receiver.getEnergyContainer().getEnergy() == capacity - 80 + 7_200 + 8_000
                                    && restored.energy().getEnergy() == 0 && restored.burnRemaining() == 0
                                    && restored.getInventorySlots(null).getFirst().isEmpty(),
                            "The same native wire must deliver 7,200 J from the paid chamber batch and 8,000 J from the next coal");
                    LogUtils.getLogger().info("MKE_REACTION_CHAMBER_QA: native cable settled 7200 J accelerated coal and 8000 J normal coal");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "reactionChamberTail", timeoutTicks = 129)
    public static void aCombiningLavaBatchPersistsItsPartialFinalTickAcrossThrottleAndReadback(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.LAVA.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        test.assertTrue(MachineUpgrades.installComponent(dynamo, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.REACTION_CHAMBER_AUGMENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 1, EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "Use the actual two installed parts to change a single dose of lava");
        long max = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(max - 8_960);
        var inlet = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, dynamo.getBlockPos(),
                RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        test.assertTrue(inlet != null && inlet.fill(new FluidStack(Fluids.LAVA, 125), FluidAction.EXECUTE) == 125,
                "Supply one measured lava dose through the native side");
        test.runAfterDelay(64, () -> {
            var reserved = burn(test, dynamo);
            test.assertTrue(dynamo.fuelTank().isEmpty() && dynamo.energy().getEnergy() == max && reserved.getInt("duration") == 57
                            && reserved.getInt("remaining") == 1 && reserved.getInt("rate") == 160 && reserved.getInt("last_rate") == 40,
                    "9,000 J at 160 J/t must leave the last 40 J saved in a full dynamo");
            test.assertTrue(MachineUpgrades.removeAugment(dynamo, 0).is(EnthalpyItems.REACTION_CHAMBER_AUGMENT.get())
                            && MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack()) == InstallResult.INSTALLED,
                    "The same last part of the burn must continue after fitting the actual throttle");
            dynamo.energy().setEnergy(max - 39);
            test.runAfterDelay(9, () -> {
                var partial = burn(test, dynamo);
                int paid = partial.getInt("paid_in_tick");
                test.assertTrue(paid > 0 && paid < 39 && partial.getInt("last_rate") == 40
                                && dynamo.energy().getEnergy() == max - 39 + paid,
                        "The throttle must produce some of the final 40 J and record the actual partial debit");
                var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
                test.assertTrue(partial.equals(burn(test, restored))
                                && MachineUpgrades.removeAugment(restored, 0).is(EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.get()),
                        "The actual region read must keep both the final allocation and the already produced fraction");
                test.runAfterDelay(6, () -> {
                    test.assertTrue(partial.equals(burn(test, restored)), "A one-joule shortage still prohibits the final ordinary payout");
                    restored.energy().setEnergy(max - (40 - paid));
                    test.runAfterDelay(4, () -> {
                        test.assertTrue(restored.burnRemaining() == 0 && restored.energy().getEnergy() == max && restored.fuelTank().isEmpty(),
                                "Once the exact last allocation fits, it must settle once without any extra lava or joules");
                        LogUtils.getLogger().info("MKE_REACTION_CHAMBER_QA: 9000 J lava burn conserved a partially paid final 40 J");
                        test.succeed();
                    });
                });
            });
        });
    }

    private static CompoundTag burn(GameTestHelper test, CombustionDynamoTile dynamo) {
        return dynamo.saveWithoutMetadata(test.getLevel().registryAccess()).getCompound(BURN);
    }

    @GameTest(template = "phase2", timeoutTicks = 610)
    public static void aThrottledBurnKeepsItsExactFuelBudgetAcrossSaveAndRemoval(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var throttle = EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack();
        test.assertTrue(test.getLevel().getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:generator_throttle_augment")).isPresent()
                        && MachineUpgrades.installAugment(dynamo, 0, throttle) == InstallResult.COMPONENT_REQUIRED
                        && MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "The throttle recipe must load and require a hardened component");
        long start = dynamo.energy().getMaxEnergy() - 7;
        dynamo.energy().setEnergy(start);
        var fuel = dynamo.getInventorySlots(null).getFirst();
        fuel.setStack(new ItemStack(Items.COAL, 2));
        test.runAfterDelay(8, () -> {
            test.assertTrue(dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == start && fuel.getCount() == 2,
                    "Without the augment, fewer than 40 J of room must defer ignition");
            test.assertTrue(MachineUpgrades.installAugment(dynamo, 0, throttle) == InstallResult.INSTALLED && throttle.isEmpty(),
                    "Install the physical throttle in the existing socket");
            test.runAfterDelay(13, () -> {
                test.assertTrue(dynamo.energy().getEnergy() == start + 7 && dynamo.burnRemaining() == 200 && fuel.getCount() == 1,
                        "Exactly seven partial joules must close the gap before the next fuel can ignite");
                var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
                test.assertTrue(restored.energy().getEnergy() == start + 7 && restored.burnRemaining() == 200
                                && MachineUpgrades.stats(restored).throttleMinimumRate().orElseThrow() == 0D,
                        "The full buffer and the current batch must survive region readback");
                test.assertTrue(MachineUpgrades.removeAugment(restored, 0).is(EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.get())
                                && MachineUpgrades.stats(restored).throttleMinimumRate().isEmpty(),
                        "Removing the throttle must restore the normal production rate without abandoning the partial batch");
                var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, restored);
                test.runAfterDelay(560, () -> {
                    test.assertTrue(restored.burnRemaining() == 0 && restored.energy().getEnergy() == 0
                                    && restored.getInventorySlots(null).getFirst().isEmpty()
                                    && cube.getEnergyContainer().getEnergy() == start + 16_000,
                            "The native cable must deliver the original buffer plus exactly 8,000 J per coal. Receiver: "
                                    + cube.getEnergyContainer().getEnergy() + ", buffer: " + restored.energy().getEnergy()
                                    + ", remaining ticks: " + restored.burnRemaining());
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 30)
    public static void everyDynamoSupportsThrottlingAndAFluidBurnTracksBufferRoom(GameTestHelper test) {
        for (var variant : Variant.values()) {
            test.setBlock(MACHINE, variant.block());
            CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
            test.assertTrue(MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                            && MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack()) == InstallResult.INSTALLED,
                    "The data pack must opt in the actual generator variant: " + variant);
        }
        test.setBlock(MACHINE, Variant.LAVA.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack());
        MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.GENERATOR_THROTTLE_AUGMENT.toStack());
        long max = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(max / 2);
        var input = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, dynamo.getBlockPos(),
                RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        test.assertTrue(input != null && input.fill(new FluidStack(Fluids.LAVA, 250), FluidAction.EXECUTE) == 250,
                "Supply two real fuel doses through the native fluid capability");
        test.runAfterDelay(1, () -> {
            test.assertTrue(dynamo.energy().getEnergy() == max / 2 + 40 && dynamo.fuelTank().getFluidAmount() == 125
                            && dynamo.burnRemaining() == 100,
                    "A half-empty buffer must generate 40 of the rated 80 J in one tick and only ignite one dose");
            dynamo.energy().setEnergy(max - 5);
            test.runAfterDelay(8, () -> {
                test.assertTrue(dynamo.energy().getEnergy() == max && dynamo.fuelTank().getFluidAmount() == 125
                                && dynamo.burnRemaining() == 100,
                        "Five partial joules must fill the buffer without consuming another dose or a full nominal burn tick");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 670)
    public static void fuelRecoveryLocksItsOwnBatchAcrossSaveAndRemoval(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var recovery = EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.toStack();
        var component = EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack();
        test.assertTrue(MachineUpgrades.installAugment(dynamo, 0, recovery) == InstallResult.COMPONENT_REQUIRED
                        && recovery.getCount() == 1
                        && MachineUpgrades.installComponent(dynamo, component) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 0, recovery) == InstallResult.INSTALLED
                        && component.isEmpty() && recovery.isEmpty()
                        && dynamo.energy().getMaxEnergy() == 48_000
                        && MachineUpgrades.stats(dynamo).generatorBurnTicks(200) == 250,
                "The shared components must consume one item per installation and grant the configured capacity and yield");
        dynamo.energy().setEnergy(47_960);
        dynamo.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.COAL, 2));
        test.runAfterDelay(9, () -> {
            test.assertTrue(dynamo.energy().getEnergy() == 48_000 && dynamo.burnRemaining() == 249
                            && dynamo.getInventorySlots(null).getFirst().getStack().getCount() == 1,
                    "Only one augmented fuel can ignite before the buffer stalls");
            var restored = CombustionDynamoIntegrationTest.readFromRegion(test, dynamo);
            test.assertTrue(restored.burnRemaining() == 249 && restored.energy().getEnergy() == 48_000
                            && MachineUpgrades.stats(restored).generatorBurnTicks(200) == 250
                            && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.get()),
                    "Reload must retain both installed data and the fixed, paid burn");
            test.assertTrue(MachineUpgrades.removeAugment(restored, 0).is(EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.get())
                            && MachineUpgrades.removeComponent(restored).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                            && MachineUpgrades.stats(restored).generatorBurnTicks(200) == 200
                            && restored.energy().getMaxEnergy() == 32_000 && restored.energy().getNeeded() == 0
                            && restored.energy().getEnergy() == 48_000 && restored.burnRemaining() == 249,
                    "Disassembly must return both parts and preserve overflow and prepaid time");
            var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, restored);
            test.runAfterDelay(620, () -> {
                test.assertTrue(restored.energy().getEnergy() == 0 && restored.burnRemaining() == 0
                                && restored.getInventorySlots(null).getFirst().isEmpty()
                                && cube.getEnergyContainer().getEnergy() == 47_960 + 10_000 + 8_000,
                        "The first coal must pay 10000 J and the next 8000 J. Received "
                                + cube.getEnergyContainer().getEnergy() + ", buffer " + restored.energy().getEnergy()
                                + ", burn ticks " + restored.burnRemaining());
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 120)
    public static void outputCoilAdjustsNativeCableTransferAndTheMenuPreview(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        test.setBlock(new BlockPos(2, 1, 0), MekanismBlocks.ENERGIZED_SMELTER.get());
        var smelter = test.getBlockEntity(new BlockPos(2, 1, 0));
        var coil = EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack();
        test.assertTrue(MachineUpgrades.installAugment(smelter, 0, coil) == InstallResult.WRONG_MACHINE
                        && coil.getCount() == 1
                        && MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 0, coil) == InstallResult.INSTALLED
                        && MachineUpgrades.stats(dynamo).generatorBurnTicks(200) == 200,
                "The output coil must fit a generator and leave the fuel's energy budget unchanged");
        assertMenu(test, dynamo);
        var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, dynamo);
        test.runAfterDelay(10, () -> {
            dynamo.energy().setEnergy(32_000);
            test.runAfterDelay(5, () -> {
                long start = dynamo.energy().getEnergy();
                test.runAfterDelay(10, () -> {
                    long boosted = dynamo.energy().getEnergy();
                    test.assertTrue(start - boosted == 2_560, "Ten powered ticks must export exactly 2560 J with the coil");
                    test.assertTrue(MachineUpgrades.removeAugment(dynamo, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get()),
                            "The coil must be detachable during transfer");
                    test.runAfterDelay(10, () -> {
                        long stored = dynamo.energy().getEnergy();
                        test.assertTrue(boosted - stored == 1_280 && Math.abs(32_000 - stored - cube.getEnergyContainer().getEnergy()) <= 128,
                                "Removing the coil must restore 128 J/t and preserve the charge in the cable and receiver");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2")
    public static void dismantlingKeepsTheGeneratorPartsAndEnergyBeyondBaseCapacity(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.SOLID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        test.assertTrue(MachineUpgrades.installComponent(dynamo, EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(dynamo, 0, EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The generating parts must enable an expanded buffer");
        dynamo.energy().setEnergy(47_000);
        var restored = (CombustionDynamoTile) BufferIntegrationTest.dismantleAndPlace(test, dynamo);
        test.assertTrue(restored.energy().getEnergy() == 47_000 && restored.energy().getMaxEnergy() == 48_000
                        && MachineUpgrades.component(restored).is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())
                        && MachineUpgrades.augment(restored, 0).is(EnthalpyItems.GENERATOR_OUTPUT_AUGMENT.get())
                        && MachineUpgrades.stats(restored).generatorExportRate(128) == 256,
                "The carried generator must restore the expanded buffer and both parts from its single block drop");
        test.succeed();
    }

    @SuppressWarnings("removal")
    private static void assertMenu(GameTestHelper test, CombustionDynamoTile dynamo) {
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            var preview = MachineAugmentPreview.capture(dynamo);
            test.assertTrue(preview.mode() == MachineAugmentPreview.Mode.GENERATOR && (preview.activeMask() & 1) != 0
                            && preview.fuelDuration() == 1_000 && preview.export() == 2_000 && preview.capacity() == 1_500,
                    "The integrated generator window must show its fuel and export values");
        } finally {
            test.getLevel().getServer().getPlayerList().remove(player);
        }
    }
}
