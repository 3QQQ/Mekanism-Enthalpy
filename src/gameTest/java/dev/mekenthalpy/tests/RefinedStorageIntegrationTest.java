package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class RefinedStorageIntegrationTest {
    @GameTest(template = "phase2", batch = "refinedStorageIntegration", timeoutTicks = 108)
    public static void refineryPreservesWorkbenchRatioAndFeedsAnActualStorageCasing(GameTestHelper test) {
        var level = test.getLevel();
        var recipes = level.getRecipeManager();
        var id = ResourceLocation.parse("mekenthalpy:integration/refinedstorage/quartz_enriched_iron");
        boolean installed = ModList.get().isLoaded("refinedstorage");
        test.assertTrue(recipes.byKey(id).isPresent() == installed, "The optional alloy must follow the actual mod condition");
        if (!installed) {
            test.succeed();
            return;
        }
        var threeIronAndQuartz = CraftingInput.of(2, 2, List.of(new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.IRON_INGOT), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.QUARTZ)));
        var crafting = recipes.getRecipeFor(RecipeType.CRAFTING, threeIronAndQuartz, level).orElseThrow();
        var expected = stack("refinedstorage:quartz_enriched_iron", 4);
        test.assertTrue(crafting.id().equals(ResourceLocation.parse("refinedstorage:quartz_enriched_iron"))
                        && ItemStack.matches(crafting.value().assemble(threeIronAndQuartz, level.registryAccess()), expected),
                "The native workbench must retain its original three-plus-one to four ratio");

        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, Variant.BASIC.block());
        InductionReclaimerTile tile = test.getBlockEntity(pos);
        feed(test, tile, 0, new ItemStack(Items.IRON_INGOT, 3), new ItemStack(Items.QUARTZ));
        feed(test, tile, 1, stack("mekanism:dust_iron", 3), stack("mekanism:dust_quartz", 1));
        feed(test, tile, 2, new ItemStack(Items.IRON_INGOT, 2), new ItemStack(Items.QUARTZ));
        tile.energy().setEnergy(1_600);
        test.runAfterDelay(13, () -> {
            var saved = tile.saveWithFullMetadata(level.registryAccess());
            var work = saved.getList("mekenthalpy_metal_reclaiming_lines", Tag.TAG_COMPOUND);
            test.assertTrue(tile.progressTicks(0) == 10 && tile.progressTicks(1) == 10 && tile.progressTicks(2) == 0
                            && tile.energy().getEnergy() == 0
                            && work.getCompound(0).getString("recipe").equals(id.toString())
                            && work.getCompound(1).getString("recipe").equals(id.toString()),
                    "Both valid lines must pay for ten ticks, while the short line stays inactive");
            var restored = (InductionReclaimerTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), saved,
                    level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getList("mekenthalpy_metal_reclaiming_lines",
                            Tag.TAG_COMPOUND).equals(work),
                    "The factory must retain its paid signatures across loading");
            restored.energy().setEnergy(11_200);
        });
        test.runAfterDelay(89, () -> {
            InductionReclaimerTile restored = test.getBlockEntity(pos);
            var output = port(test, restored, RelativeSide.FRONT);
            var casingGrid = new ArrayList<ItemStack>();
            for (int line = 0; line < 2; line++) {
                var batch = output.extractItem(line, 64, false);
                test.assertTrue(ItemStack.matches(batch, expected)
                                && port(test, restored, RelativeSide.LEFT).getStackInSlot(line).isEmpty()
                                && port(test, restored, RelativeSide.BACK).getStackInSlot(line).isEmpty(),
                        "Each full batch must spend all its inputs and deliver four Refined Storage ingots");
                for (int i = 0; i < batch.getCount(); i++) {
                    casingGrid.add(batch.copyWithCount(1));
                }
            }
            test.assertTrue(output.getStackInSlot(2).isEmpty() && restored.energy().getEnergy() == 0
                            && port(test, restored, RelativeSide.LEFT).getStackInSlot(2).getCount() == 2
                            && port(test, restored, RelativeSide.BACK).getStackInSlot(2).getCount() == 1,
                    "The underfilled third line must keep its exact raw materials");
            casingGrid.add(4, new ItemStack(Items.STONE));
            var casingInput = CraftingInput.of(3, 3, casingGrid);
            var casing = recipes.getRecipeFor(RecipeType.CRAFTING, casingInput, level).orElseThrow().value();
            test.assertTrue(ItemStack.matches(casing.assemble(casingInput, level.registryAccess()),
                            stack("refinedstorage:machine_casing", 1)),
                    "Both machine batches must be usable directly in the third-party casing");
            LogUtils.getLogger().info("MKE_RS_QA: eight actual Refined Storage ingots verified through its casing recipe");
            test.succeed();
        });
    }

    private static void feed(GameTestHelper test, InductionReclaimerTile tile, int line, ItemStack base, ItemStack flux) {
        test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(line, base, false).isEmpty()
                        && port(test, tile, RelativeSide.BACK).insertItem(line, flux, false).isEmpty(),
                "The normal scrap and additive sides must accept the alloy ingredients");
    }

    private static IItemHandler port(GameTestHelper test, InductionReclaimerTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(),
                side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "Expected native item capability " + side);
        return handler;
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }
}
