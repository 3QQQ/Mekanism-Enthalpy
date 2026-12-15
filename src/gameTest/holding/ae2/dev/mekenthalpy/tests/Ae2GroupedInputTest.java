package dev.mekenthalpy.tests;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.block.crafting.PatternProviderBlock;
import appeng.block.crafting.PushDirection;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import appeng.helpers.patternprovider.PatternProviderTarget;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.EnthalpyConfigurableTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import java.util.List;
import java.util.concurrent.Future;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class Ae2GroupedInputTest {
    private static final BlockPos POS = new BlockPos(1, 1, 1);

    private static PatternProviderTarget target(EnthalpyConfigurableTile tile, Direction side, DataType itemMode) {
        var face = RelativeSide.fromDirections(tile.getDirection(), side);
        for (var type : new TransmissionType[]{TransmissionType.ITEM, TransmissionType.FLUID}) {
            var config = tile.getConfig().getConfig(type);
            if (config != null) {
                var mode = type == TransmissionType.ITEM ? itemMode : DataType.INPUT;
                config.setDataType(mode, face);
                tile.getConfig().sideChanged(type, face);
            }
        }
        return PatternProviderTarget.get(tile.getLevel(), tile.getBlockPos(), tile, side, IActionSource.empty());
    }

    private static void send(GameTestHelper test, PatternProviderTarget target, AEKey key, long amount, long expected) {
        test.assertTrue(target != null && target.insert(key, amount, Actionable.SIMULATE) == expected,
                "Unexpected simulated insertion for " + key);
        test.assertTrue(target.insert(key, amount, Actionable.MODULATE) == expected, "Unexpected real insertion for " + key);
    }

    private static AEItemKey tin() {
        return AEItemKey.of(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekanism:ingot_tin")).orElseThrow());
    }

    @GameTest(template = "phase2", batch = "aeMixed")
    public static void reversedBronzeSurvivesSaveAndPaysOnce(GameTestHelper test) {
        test.setBlock(POS, InductionReclaimerBlocks.Variant.MACHINE.block());
        InductionReclaimerTile tile = test.getBlockEntity(POS);
        send(test, target(tile, Direction.UP, DataType.INPUT_OUTPUT), tin(), 1, 1);
        var level = test.getLevel();
        var saved = tile.saveWithFullMetadata(level.registryAccess());
        var restored = (InductionReclaimerTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), saved, level.registryAccess());
        level.setBlockEntity(restored);
        var port = target(restored, Direction.UP, DataType.INPUT_OUTPUT);
        var copper = AEItemKey.of(Items.COPPER_INGOT);
        test.assertTrue(port.insert(copper, 3, Actionable.SIMULATE) == 3 && saved.equals(restored.saveWithFullMetadata(level.registryAccess())),
                "AE2 simulation must leave the input and routing state intact");
        send(test, port, copper, 3, 3);
        var slots = restored.getInventorySlots(null);
        test.assertTrue(slots.get(0).getCount() == 3 && slots.get(0).getStack().is(Items.COPPER_INGOT)
                && slots.get(1).getCount() == 1 && slots.get(1).getStack().is(tin().getItem()), "Tin was not moved to the partner role");
        restored.energy().setEnergy(4_800);
        for (int i = 0; i < 80; i++) AddonPowerTest.tick(test, restored);
        var bronze = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekanism:ingot_bronze")).orElseThrow();
        test.assertTrue(slots.get(0).isEmpty() && slots.get(1).isEmpty() && slots.get(2).getStack().is(bronze)
                && slots.get(2).getCount() == 4 && restored.energy().getEnergy() == 0, "Wrong bronze material or energy balance");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "aeFixed")
    public static void manualDedicatedAndSealedSlotsCannotMove(GameTestHelper test) {
        test.setBlock(POS, InductionReclaimerBlocks.Variant.MACHINE.block());
        InductionReclaimerTile tile = test.getBlockEntity(POS);
        var group = target(tile, Direction.UP, DataType.INPUT);
        var primary = target(tile, Direction.NORTH, DataType.INPUT_1);
        var slots = tile.getInventorySlots(null);
        var copper = AEItemKey.of(Items.COPPER_INGOT);
        slots.getFirst().insertItem(tin().toStack(), Action.EXECUTE, AutomationType.MANUAL);
        send(test, group, copper, 3, 0);
        slots.getFirst().setStack(ItemStack.EMPTY);
        send(test, primary, tin(), 1, 1);
        send(test, group, copper, 3, 0);
        slots.getFirst().setStack(ItemStack.EMPTY);
        send(test, group, tin(), 1, 1);
        slots.get(1).setStack(EnthalpyItems.SLOT_SEAL.toStack());
        send(test, group, copper, 3, 0);
        test.assertTrue(slots.get(1).getStack().is(EnthalpyItems.SLOT_SEAL.get()) && slots.get(0).getStack().is(tin().getItem()),
                "Blocked input must not be displaced");
        slots.get(1).setStack(ItemStack.EMPTY);
        send(test, group, copper, 3, 3);
        tile.energy().setEnergy(1_200);
        AddonPowerTest.tick(test, tile);
        var state = tile.saveWithFullMetadata(test.getLevel().registryAccess());
        send(test, group, AEItemKey.of(Items.REDSTONE), 4, 0);
        test.assertTrue(tile.progressTicks() > 0 && state.equals(tile.saveWithFullMetadata(test.getLevel().registryAccess())),
                "No new input role may invalidate an ongoing batch");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "aePending")
    public static void completeTheWaitingLaneBeforeOpeningAnEmptyLane(GameTestHelper test) {
        test.setBlock(POS, InductionReclaimerBlocks.Variant.BASIC.block());
        InductionReclaimerTile smelter = test.getBlockEntity(POS);
        var port = target(smelter, Direction.UP, DataType.INPUT_OUTPUT);
        var slots = smelter.getInventorySlots(null);
        slots.get(9).setStack(new ItemStack(Items.COPPER_INGOT, 3));
        send(test, port, tin(), 1, 1);
        test.assertTrue(slots.getFirst().isEmpty() && slots.get(10).getStack().is(tin().getItem()), "Tin must meet the existing copper");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "aeWater")
    public static void dirtFollowsTheFilledTank(GameTestHelper test) {
        test.setBlock(POS, FluidTransposerBlocks.Variant.BASIC.block());
        FluidTransposerTile tile = test.getBlockEntity(POS);
        var port = target(tile, Direction.UP, DataType.INPUT_OUTPUT);
        tile.inputTank(2).setStack(new FluidStack(Fluids.WATER, 1_000));
        send(test, port, AEItemKey.of(Items.DIRT), 4, 4);
        tile.energy().setEnergy(40);
        AddonPowerTest.tick(test, tile);
        test.assertTrue(tile.progressTicks(2) == 1 && tile.getInventorySlots(null).getFirst().isEmpty(),
                "Dirt and water must be on the same lane");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "aePattern", timeoutTicks = 500)
    public static void craftMudThroughOneProviderWithoutReturningFeedWater(GameTestHelper test) {
        craftMud(test, AEBlocks.PATTERN_PROVIDER.block().defaultBlockState(), true, provider -> {});
    }

    static void craftMud(GameTestHelper test, net.minecraft.world.level.block.state.BlockState state, boolean eject,
            java.util.function.Consumer<PatternProviderBlockEntity> setup) {
        var pos = new BlockPos(0, 1, 0);
        test.setBlock(pos.above(), FluidTransposerBlocks.Variant.MACHINE.block());
        FluidTransposerTile machine = test.getBlockEntity(pos.above());
        var face = RelativeSide.fromDirections(machine.getDirection(), Direction.DOWN);
        for (var transmission : List.of(TransmissionType.ITEM, TransmissionType.FLUID)) {
            var config = machine.getConfig().getConfig(transmission);
            config.setDataType(DataType.INPUT_OUTPUT, face);
            config.setEjecting(eject);
            machine.getConfig().sideChanged(transmission, face);
        }
        test.setBlock(pos.below(), AEBlocks.CREATIVE_ENERGY_CELL.block());
        test.setBlock(pos, state.hasProperty(PatternProviderBlock.PUSH_DIRECTION)
                ? state.setValue(PatternProviderBlock.PUSH_DIRECTION, PushDirection.UP) : state);
        test.setBlock(pos.east(), AEBlocks.DRIVE.block());
        test.setBlock(pos.south(), AEBlocks.CRAFTING_STORAGE_16K.block());
        PatternProviderBlockEntity provider = test.getBlockEntity(pos);
        setup.accept(provider);
        DriveBlockEntity drive = test.getBlockEntity(pos.east());
        drive.getInternalInventory().setItemDirect(0, AEItems.ITEM_CELL_4K.stack());
        drive.getInternalInventory().setItemDirect(1, AEItems.FLUID_CELL_4K.stack());
        var feed = List.of(new GenericStack(AEFluidKey.of(Fluids.WATER), 1_000), new GenericStack(AEItemKey.of(Items.DIRT), 4));
        var mud = AEItemKey.of(Items.MUD);
        var pattern = PatternDetailsHelper.encodeProcessingPattern(feed, List.of(new GenericStack(mud, 4)));
        provider.getLogic().getPatternInv().setItemDirect(0, pattern);
        provider.getLogic().updatePatterns();
        var source = IActionSource.ofMachine(provider);
        machine.energy().setEnergy(4_800);
        test.runAfterDelay(25, new Runnable() {
            private Future<ICraftingPlan> calculation;
            private boolean submitted;

            @Override
            public void run() {
                var grid = provider.getMainNode().getGrid();
                if (grid != null && provider.getMainNode().isActive() && drive.getMainNode().isActive()) {
                    var crafting = grid.getCraftingService();
                    var storage = grid.getStorageService().getInventory();
                    if (calculation == null && !crafting.getCpus().isEmpty() && crafting.isCraftable(mud)) {
                        for (var entry : feed) {
                            long count = entry.amount() * 2;
                            test.assertTrue(storage.insert(entry.what(), count, Actionable.MODULATE, source) == count, "ME cell rejected input");
                        }
                        calculation = crafting.beginCraftingCalculation(test.getLevel(), () -> source, mud, 8, CalculationStrategy.REPORT_MISSING_ITEMS);
                    } else if (!submitted && calculation != null && calculation.isDone()) {
                        var result = crafting.submitJob(calculation.resultNow(), null, null, false, source);
                        test.assertTrue(result.successful(), "ME CPU rejected processing pattern");
                        submitted = true;
                    } else if (submitted) {
                        var contents = storage.getAvailableStacks();
                        if (contents.get(mud) == 8) {
                            test.assertTrue(contents.get(AEFluidKey.of(Fluids.WATER)) == 0 && contents.get(AEItemKey.of(Items.DIRT)) == 0
                                    && machine.inputTank().isEmpty() && machine.energy().getEnergy() == 0,
                                    "Two crafts must spend exactly eight dirt, 2,000 mB water and 4,800 J");
                            test.succeed();
                            return;
                        }
                    }
                }
                test.runAfterDelay(1, this::run);
            }
        });
    }

    @GameTest(template = "phase2", batch = "aeNutrient")
    public static void fertilizerAndWaterFollowSeed(GameTestHelper test) {
        test.setBlock(POS, OrganicInfuserBlocks.Variant.BASIC.block());
        OrganicInfuserTile tile = test.getBlockEntity(POS);
        var port = target(tile, Direction.UP, DataType.INPUT_OUTPUT);
        var slots = tile.getInventorySlots(null);
        slots.get(7).setStack(new ItemStack(Items.WHEAT_SEEDS));
        send(test, port, AEItemKey.of(Items.BONE_MEAL), 1, 1);
        send(test, port, AEFluidKey.of(Fluids.WATER), 250, 250);
        tile.energy().setEnergy(100);
        AddonPowerTest.tick(test, tile);
        test.assertTrue(slots.get(1).isEmpty() && slots.get(8).getStack().is(Items.BONE_MEAL) && tile.liquid(2).getFluidAmount() == 250
                && tile.progressTicks(2) == 1 && tile.energyUsed() == 80, "Fertilizer must actually discount the paid lane");
        test.succeed();
    }
}
