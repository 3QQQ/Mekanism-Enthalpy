package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import java.math.BigDecimal;
import java.math.RoundingMode;
import mekanism.api.Upgrade;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismFluids;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyboostqa")
@PrefixGameTestTemplate(false)
public final class ProcessingBoostTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final BlockPos FACTORY = new BlockPos(2, 1, 0);

    @GameTest(template = "phase2", batch = "stackedProcessingBoost", timeoutTicks = 130)
    public static void nativeSmeltersStackFourPartsAndKeepPaidBoostThroughReadback(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(MACHINE, MekanismBlocks.ENERGIZED_SMELTER.get());
        test.setBlock(FACTORY, MekanismBlocks.getFactory(FactoryTier.BASIC, FactoryType.SMELTING).get());
        TileEntityEnergizedSmelter machine = test.getBlockEntity(MACHINE);
        TileEntityFactory<?> factory = test.getBlockEntity(FACTORY);
        nativeUpgrades(machine);
        nativeUpgrades(factory);
        int nativeTicks = machine.getTicksRequired();
        int factoryTicks = factory.getTicksRequired();
        long rawFee = machine.getEnergyContainer().getEnergyPerTick();
        long rawFactoryFee = factory.getEnergyContainer().getEnergyPerTick();
        installParts(test, machine);
        installParts(test, factory);
        int ticks = accelerated(nativeTicks);
        long fee = scaled(rawFee, "4.8");
        int factoryDuration = accelerated(factoryTicks);
        long factoryFee = scaled(rawFactoryFee, "4.8");
        test.assertTrue(machine.getTicksRequired() == ticks && factory.getTicksRequired() == factoryDuration
                        && machine.getEnergyContainer().getEnergyPerTick() == fee && factory.getEnergyContainer().getEnergyPerTick() == factoryFee,
                "Apply the integral ×3 processing rate, ×0.55 work time and ×2 fee, then ×0.8 energy efficiency after native upgrades");
        machine.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).findFirst().orElseThrow()
                .setStack(new ItemStack(Items.RAW_IRON));
        factory.getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance).forEach(slot -> slot.setStack(new ItemStack(Items.RAW_IRON)));
        machine.getEnergyContainer().setEnergy(ticks * fee);
        factory.getEnergyContainer().setEnergy(factoryDuration * factoryFee * 3L);

        test.runAfterDelay(6, () -> {
            int paid = machine.getOperatingTicks();
            test.assertTrue(paid > 0 && paid < ticks && machine.getEnergyContainer().getEnergy() == (ticks - paid) * fee,
                    "The original machine must already have paid exactly for the work it has completed");
            test.assertTrue(MachineUpgrades.removeAugment(machine, 1).is(EnthalpyItems.MACHINE_SPEED_AUGMENT.get()), "Retrieve the installed amplifier");
            var pos = machine.getBlockPos();
            var saved = machine.saveWithFullMetadata(level.registryAccess());
            var restored = (TileEntityEnergizedSmelter) BlockEntity.loadStatic(pos, machine.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.getTicksRequired() == ticks && restored.getEnergyContainer().getEnergyPerTick() == fee
                            && restored.getOperatingTicks() == paid && MachineUpgrades.augment(restored, 1).isEmpty(),
                    "An in-flight profile must retain both its speed and surcharge after the amplifier is removed and the tile reloads");
            test.runAfterDelay(Math.max(ticks, factoryDuration) + 4, () -> {
                test.assertTrue(restored.getEnergyContainer().getEnergy() == 0 && restored.getOperatingTicks() == 0
                                && restored.getInventorySlots(null).stream().anyMatch(slot -> slot.getStack().is(Items.IRON_INGOT) && slot.getCount() == 1)
                                && restored.getTicksRequired() == Math.ceilDiv(nativeTicks, 3)
                                && restored.getEnergyContainer().getEnergyPerTick() == scaled(rawFee, "2.4"),
                        "The paid recipe must finish once, and the next recipe must honor only the remaining parts");
                var outputs = factory.getInventorySlots(null).stream().filter(OutputInventorySlot.class::isInstance).toList();
                test.assertTrue(factory.getEnergyContainer().getEnergy() == 0 && outputs.size() == 3
                                && outputs.stream().allMatch(slot -> slot.getStack().is(Items.IRON_INGOT) && slot.getCount() == 1),
                        "Every factory lane must debit exactly once at the same compounded native rate");
                LogUtils.getLogger().info("MKE_PROCESSING_STACK_NATIVE_OK native={} fast={} fee={} three-line fee={}",nativeTicks,ticks,ticks * fee,factoryDuration * factoryFee * 3L);
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "stackedFractionationBoost", timeoutTicks = 140)
    public static void fractionatorKeepsTheProfileOfPaidJobsAndAppliesNewPartsToTheNextBatch(GameTestHelper test) {
        test.setBlock(MACHINE, FractionatorBlocks.Variant.BASIC.block());
        FractionatorTile machine = test.getBlockEntity(MACHINE);
        nativeUpgrades(machine);
        int nativeTicks = MekanismUtils.getTicks(machine, 80);
        long nativeFee = MekanismUtils.getEnergyPerTick(machine, 40);
        test.assertTrue(MachineUpgrades.installComponent(machine, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(machine, 0, EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The integral rate and efficiency parts must work with native speed and energy upgrades");
        int originalDuration = Math.ceilDiv(nativeTicks, 3);
        long originalFee = scaled(nativeFee, "2.4");
        for (int line = 0; line < 3; line++) machine.tank(line,0).setStack(MekanismFluids.BRINE.asStack(1000));
        machine.energy().setEnergy(originalDuration * originalFee * 3L);
        test.runAfterDelay(5, () -> {
            test.assertTrue(machine.progress(0) > 0 && machine.progress(0) < originalDuration, "Begin three paid jobs at the integral-only rate");
            test.assertTrue(MachineUpgrades.installAugment(machine, 1, EnthalpyItems.MACHINE_SPEED_AUGMENT.toStack()) == InstallResult.INSTALLED,
                    "Install the amplifier without consuming any paid job or component slot");
            test.assertTrue(MachineUpgrades.stats(machine).processingTicks(nativeTicks) == originalDuration,
                    "Already paid jobs retain their original calculation until the three lanes finish");
            test.runAfterDelay(originalDuration + 5, () -> {
                assertProducts(test, machine, 750, 250);
                int duration = accelerated(nativeTicks);
                long fee = scaled(nativeFee, "4.8");
                for (int line = 0; line < 3; line++) machine.tank(line,0).setStack(MekanismFluids.BRINE.asStack(1000));
                machine.energy().setEnergy(duration * fee * 3L);
                test.runAfterDelay(duration + 4, () -> {
                    assertProducts(test, machine, 1500, 500);
                    LogUtils.getLogger().info("MKE_PROCESSING_STACK_FRACTIONATOR_OK first_ticks={} second_ticks={} second_total_j={}", originalDuration, duration, duration * fee * 3L);
                    test.succeed();
                });
            });
        });
    }

    private static void assertProducts(GameTestHelper test, FractionatorTile machine, int water, int brine) {
        test.assertTrue(machine.energy().getEnergy() == 0, "Every line must settle only the expected budget");
        for (int line = 0; line < 3; line++) {
            test.assertTrue(machine.progress(line) == 0 && machine.tank(line,0).isEmpty()
                            && machine.tank(line,1).getFluidAmount() == water && machine.tank(line,2).getFluidAmount() == brine,
                    "Each line must settle one batch without losing volume or replaying the paid sample");
        }
    }

    private static void nativeUpgrades(mekanism.common.tile.base.TileEntityMekanism tile) {
        tile.getComponent().addUpgrades(Upgrade.SPEED, 1);
        tile.getComponent().addUpgrades(Upgrade.ENERGY, 1);
    }

    private static void installParts(GameTestHelper test, BlockEntity machine) {
        test.assertTrue(MachineUpgrades.installComponent(machine, EnthalpyItems.REINFORCED_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(machine, 0, EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installAugment(machine, 1, EnthalpyItems.MACHINE_SPEED_AUGMENT.toStack()) == InstallResult.INSTALLED,
                "The full integral, efficiency and amplifier combination must install through the registered rules");
    }

    private static int accelerated(int nativeTicks) {
        return (int)Math.ceilDiv(55L * nativeTicks, 300L);
    }

    private static long scaled(long value, String factor) {
        return BigDecimal.valueOf(value).multiply(new BigDecimal(factor)).setScale(0, RoundingMode.UP).longValueExact();
    }
}
