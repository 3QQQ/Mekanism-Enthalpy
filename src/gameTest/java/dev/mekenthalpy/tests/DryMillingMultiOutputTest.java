package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class DryMillingMultiOutputTest {
    private static final String WORK = "mekenthalpy_metal_reclaiming_work";
    private static final String LINES = "mekenthalpy_metal_reclaiming_lines";

    @GameTest(template = "phase2", batch = "dryMillingMultiOutput", timeoutTicks = 108)
    public static void fourCommittedProductsAndBothSharedSlotsSurviveFactoryMigration(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Variant.PULVERIZER.block());
        InductionReclaimerTile tile = test.getBlockEntity(pos);
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.BARRIER), false).isEmpty(),
                "The deterministic four-product test feed must enter the native inlet");
        tile.getInventorySlots(null).getLast().setStack(new ItemStack(Items.DIRT, 64));
        tile.energy().setEnergy(6_400);
        test.runAfterDelay(8, () -> {
            test.assertTrue(tile.progressTicks() == 0 && tile.energy().getEnergy() == 6_400,
                    "A blocked fourth product must prevent energy and progress from being spent");
            tile.getInventorySlots(null).get(5).setStack(new ItemStack(Items.GRAVEL, 4));
            tile.getInventorySlots(null).getLast().setStack(new ItemStack(Items.EMERALD, 2));
            tile.energy().setEnergy(800);
        });
        test.runAfterDelay(22, () -> {
            var level = test.getLevel();
            var work = tile.saveWithoutMetadata(level.registryAccess()).getCompound(WORK);
            var sample = work.getCompound("mineral");
            test.assertTrue(work.getInt("ticks") == 10 && sample.getInt("primary") == 1 && sample.getBoolean("secondary")
                            && sample.getBoolean("tailings") && sample.getBoolean("extra_tailings") && tile.energy().getEnergy() == 0,
                    "Exactly four committed outcomes must be present before the tier change");
            var saved = tile.getUpgradeData(level.registryAccess());
            test.setBlock(pos, Variant.BASIC_PULVERIZING.block());
            InductionReclaimerTile factory = test.getBlockEntity(pos);
            factory.parseUpgradeData(level.registryAccess(), saved);
            var side = port(test, factory, RelativeSide.RIGHT);
            test.assertTrue(factory.saveWithoutMetadata(level.registryAccess()).getList(LINES, Tag.TAG_COMPOUND).getCompound(0).equals(work)
                            && ItemStack.matches(side.getStackInSlot(3), new ItemStack(Items.GRAVEL, 4))
                            && ItemStack.matches(side.getStackInSlot(4), new ItemStack(Items.EMERALD, 2))
                            && factory.progressTicks(1) == 0 && factory.progressTicks(2) == 0,
                    "The two original stocks and the one paid result must transfer without aliasing new lines");
            factory.energy().setEnergy(5_600);
        });
        test.runAfterDelay(99, () -> {
            InductionReclaimerTile factory = test.getBlockEntity(pos);
            var side = port(test, factory, RelativeSide.RIGHT);
            test.assertTrue(port(test, factory, RelativeSide.FRONT).getStackInSlot(0).is(Items.IRON_NUGGET)
                            && ItemStack.matches(side.getStackInSlot(0), new ItemStack(Items.FLINT))
                            && ItemStack.matches(side.getStackInSlot(3), new ItemStack(Items.GRAVEL, 5))
                            && ItemStack.matches(side.getStackInSlot(4), new ItemStack(Items.EMERALD, 3))
                            && port(test, factory, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                            && factory.energy().getEnergy() == 0,
                    "The remaining charge must settle all four products once after promotion");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "dryMillingMultiOutput", timeoutTicks = 96)
    public static void aPaidEmptySampleSurvivesReadbackAndStillConsumesItsInput(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        var level = test.getLevel();
        test.setBlock(pos, Variant.PULVERIZER.block());
        InductionReclaimerTile tile = test.getBlockEntity(pos);
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.STRUCTURE_VOID), false).isEmpty(),
                "The guaranteed no-output fixture must enter the native inlet");
        tile.energy().setEnergy(800);
        test.runAfterDelay(13, () -> {
            var snapshot = tile.saveWithFullMetadata(level.registryAccess());
            var paid = snapshot.getCompound(WORK);
            var sample = paid.getCompound("mineral");
            test.assertTrue(paid.getInt("ticks") == 10 && sample.contains("primary", Tag.TAG_INT)
                            && sample.getInt("primary") == 0 && tile.energy().getEnergy() == 0,
                    "The empty sampled result must still have a valid paid progress record");
            var restored = (InductionReclaimerTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(),
                    snapshot, level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getCompound(WORK).equals(paid),
                    "Reloading must accept a paid zero-product sample");
            restored.energy().setEnergy(5_600);
        });
        test.runAfterDelay(90, () -> {
            InductionReclaimerTile restored = test.getBlockEntity(pos);
            var waste = port(test, restored, RelativeSide.RIGHT);
            test.assertTrue(port(test, restored, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                            && port(test, restored, RelativeSide.FRONT).getStackInSlot(0).isEmpty()
                            && waste.getStackInSlot(0).isEmpty() && waste.getStackInSlot(1).isEmpty() && waste.getStackInSlot(2).isEmpty()
                            && restored.energy().getEnergy() == 0 && restored.progressTicks() == 0,
                    "The no-product batch must settle its input and remaining power once");
            test.succeed();
        });
    }

    private static IItemHandler port(GameTestHelper test, InductionReclaimerTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "The expected native port must exist on " + side);
        return handler;
    }
}
