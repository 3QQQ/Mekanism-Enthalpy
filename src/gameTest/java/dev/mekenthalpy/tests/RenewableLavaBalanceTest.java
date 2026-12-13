package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.EnvironmentalGeneratorBlocks;
import dev.mekenthalpy.machine.EnvironmentalGeneratorTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyboostqa")
@PrefixGameTestTemplate(false)
public final class RenewableLavaBalanceTest {
    @GameTest(template = "phase2", batch = "renewableLava", timeoutTicks = 2_400)
    public static void passiveStoneCannotPowerItsOwnMelter(GameTestHelper test) {
        var level = test.getLevel();
        var source = new BlockPos(2, 1, 4);
        test.setBlock(source, EnvironmentalGeneratorBlocks.Variant.ROCK.block());
        EnvironmentalGeneratorTile extruder = test.getBlockEntity(source);
        var pos = extruder.getBlockPos();
        EnvironmentalGeneratorTest.contain(level, pos.west(), pos, Blocks.LAVA.defaultBlockState());
        EnvironmentalGeneratorTest.contain(level, pos.east(), pos, Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.MAGMA_BLOCK.defaultBlockState());

        var gen = new BlockPos(2, 1, 1);
        test.setBlock(gen, CombustionDynamoBlocks.Variant.LAVA.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(gen);
        var side = RelativeSide.LEFT.getDirection(dynamo.getDirection());
        var meltPos = dynamo.getBlockPos().relative(side, 2);
        level.setBlockAndUpdate(meltPos, RockMelterBlocks.BLOCK.get().defaultBlockState());
        var melter = (RockMelterTile) level.getBlockEntity(meltPos);
        var pipePos = dynamo.getBlockPos().relative(side);
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        melter.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        test.assertTrue(MachineUpgrades.installComponent(dynamo, EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED
                        && MachineUpgrades.installComponent(melter, EnthalpyItems.ANTIMATTER_INTEGRAL_COMPONENT.toStack()) == InstallResult.INSTALLED,
                "Both machines need a real high-tier component");
        for (int slot = 0; slot < 4; slot++) {
            test.assertTrue(MachineUpgrades.installAugment(dynamo, slot, EnthalpyItems.GENERATOR_FUEL_RECOVERY_AUGMENT.toStack()) == InstallResult.INSTALLED
                            && MachineUpgrades.installAugment(melter, slot, EnthalpyItems.ENERGY_EFFICIENCY_AUGMENT.toStack()) == InstallResult.INSTALLED,
                    "Install each copy of fuel recovery and efficiency at slot " + slot);
        }
        test.startSequence().thenExecuteAfter(48, () -> {
            var stone = extruder.getInventorySlots(null).getFirst().extractItem(1, Action.EXECUTE, AutomationType.INTERNAL);
            var port = level.getCapability(Capabilities.ItemHandler.BLOCK, meltPos, RelativeSide.LEFT.getDirection(melter.getDirection()));
            test.assertTrue(stone.is(Items.STONE) && port != null && port.insertItem(0, stone, false).isEmpty(),
                    "Transfer one fresh stone from the unpowered igneous extruder");
            melter.energy().setEnergy(200_000);
        }).thenExecuteAfter(2_100, () -> {
            var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
            long spent = 200_000 - melter.energy().getEnergy();
            long produced = dynamo.energy().getEnergy();
            test.assertTrue(melter.getInventorySlots(null).get(1).isEmpty() && melter.outputPort().isEmpty()
                            && pipe.getTransmitter().getBufferWithFallback().isEmpty() && dynamo.fuelTank().isEmpty() && dynamo.burnRemaining() == 0
                            && produced == 8L * 244 * 80, "All eight 125 mB fuel portions must settle exactly once, generated=" + produced);
            test.assertTrue(level.getFluidState(pos.west()).isSource() && level.getFluidState(pos.east()).isSource()
                            && level.getBlockState(pos.below()).is(Blocks.MAGMA_BLOCK), "The renewable stone supply must remain intact");
            LogUtils.getLogger().info("MKE_STONE_LAVA_BALANCE spent_j={} generated_j={} net_j={}", spent, produced, produced - spent);
            test.assertTrue(produced < spent, "Free stone must not pay for its own lava: spent=" + spent + " generated=" + produced);
        }).thenSucceed();
    }
}
