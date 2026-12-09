package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.InductionReclaimerBlocks.Variant;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.recipe.MetalReclaimingRecipe;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpycreateqa")
@PrefixGameTestTemplate(false)
public final class CreateStoneIntegrationTest {
    private static final String WORK = "mekenthalpy_metal_reclaiming_work";

    @GameTest(template = "phase2", batch = "createStoneIntegration", timeoutTicks = 113)
    public static void allElevenStoneRoutesHaveDisjointFeedsAndKeepAllSamples(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getRecipeManager();
        var cases = new ArrayList<Stone>();
        for (var stone : List.of(
                new Stone("asurine", "create:asurine", "create:crushed_raw_zinc", 3_000, "create:zinc_nugget", null, null),
                new Stone("crimsite", "create:crimsite", "create:crushed_raw_iron", 4_000, "minecraft:iron_nugget", null, null),
                new Stone("ochrum", "create:ochrum", "create:crushed_raw_gold", 2_000, "minecraft:gold_nugget", null, null),
                new Stone("veridium", "create:veridium", "create:crushed_raw_copper", 8_000, "create:copper_nugget", null, null),
                new Stone("tuff", "minecraft:tuff", "create:copper_nugget", 1_000, "minecraft:gold_nugget",
                        "minecraft:iron_nugget", "create:zinc_nugget"))) {
            cases.add(stone);
            cases.add(new Stone(stone.recipe() + "_recycle", "create:cut_" + stone.recipe(), stone.primary(),
                    stone.chance(), stone.secondary(), stone.shared(), stone.extra()));
        }
        cases.add(new Stone("diorite_recycle", "create:cut_diorite", "minecraft:quartz", 2_500, null, null, null));
        boolean installed = ModList.get().isLoaded("create");
        for (var stone : cases) {
            test.assertTrue(manager.byKey(id(stone.recipe())).isPresent() == installed, "Each optional route must follow the mod condition");
        }
        if (!installed) {
            test.succeed();
            return;
        }
        var ref = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(ref);
        var origin = new BlockPos(chunk.getMinBlockX() + 4, ref.getY() + 292, chunk.getMinBlockZ() + 4);
        var machines = new ArrayList<InductionReclaimerTile>();
        var savedSamples = new ArrayList<CompoundTag>();
        var all = manager.getAllRecipesFor(MetalReclaimingRecipe.MILLING_TYPE.get());
        for (int i = 0; i < cases.size(); i++) {
            var stone = cases.get(i);
            var feed = stack(stone.input(), 1);
            var rule = (MetalReclaimingRecipe) manager.byKey(id(stone.recipe())).orElseThrow().value();
            var yield = rule.mineral().orElseThrow();
            test.assertTrue(all.stream().filter(entry -> !entry.value().resumeOnly() && entry.value().scrap().test(feed)).count() == 1
                            && !yield.primaryGuaranteed() && yield.primaryBonus() == stone.chance()
                            && rule.byproduct().map(MetalReclaimingRecipe.Byproduct::chance).orElse(0)
                                == (stone.secondary() == null ? 0 : stone.chance())
                            && yield.tailings().map(MetalReclaimingRecipe.Byproduct::chance).orElse(0)
                                == (stone.shared() == null ? 0 : stone.chance())
                            && yield.extraTailings().map(MetalReclaimingRecipe.Byproduct::chance).orElse(0)
                                == (stone.extra() == null ? 0 : stone.chance()),
                    "Raw and decorative stones must have non-overlapping rules with all recorded probabilities");
            var pos = origin.offset(2 * (i % 4), 0, 2 * (i / 4));
            level.setBlockAndUpdate(pos, Variant.PULVERIZER.block().defaultBlockState());
            var tile = (InductionReclaimerTile) level.getBlockEntity(pos);
            test.assertTrue(port(test, tile, RelativeSide.LEFT).insertItem(0, feed, false).isEmpty(),
                    "A normal mechanical inlet must accept each real registered stone");
            tile.energy().setEnergy(800);
            machines.add(tile);
        }

        test.runAfterDelay(14, () -> {
            for (int i = 0; i < cases.size(); i++) {
                var tile = machines.get(i);
                var stone = cases.get(i);
                var saved = tile.saveWithFullMetadata(level.registryAccess());
                var work = saved.getCompound(WORK);
                var sample = work.getCompound("mineral");
                test.assertTrue(work.getString("recipe").equals(id(stone.recipe()).toString()) && work.getInt("ticks") == 10
                                && sample.getInt("primary") >= 0 && sample.getInt("primary") <= 1
                                && tile.energy().getEnergy() == 0,
                        "Each real stone must have exactly one bounded sampled batch after ten paid ticks");
                var restored = (InductionReclaimerTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(),
                        saved, level.registryAccess());
                level.setBlockEntity(restored);
                test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getCompound(WORK).equals(work),
                        "Loading must preserve zero-result and multi-result stone samples equally");
                restored.energy().setEnergy(5_600);
                machines.set(i, restored);
                savedSamples.add(sample);
            }
        });
        test.runAfterDelay(94, () -> {
            for (int i = 0; i < cases.size(); i++) {
                var tile = machines.get(i);
                var stone = cases.get(i);
                var sample = savedSamples.get(i);
                var waste = port(test, tile, RelativeSide.RIGHT);
                test.assertTrue(ItemStack.matches(port(test, tile, RelativeSide.FRONT).getStackInSlot(0),
                                    stack(stone.primary(), sample.getInt("primary")))
                                && ItemStack.matches(waste.getStackInSlot(0), stack(stone.secondary(), sample.getBoolean("secondary") ? 1 : 0))
                                && ItemStack.matches(waste.getStackInSlot(1), stack(stone.shared(), sample.getBoolean("tailings") ? 1 : 0))
                                && ItemStack.matches(waste.getStackInSlot(2), stack(stone.extra(), sample.getBoolean("extra_tailings") ? 1 : 0))
                                && port(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty() && tile.energy().getEnergy() == 0,
                        "All four possible outlets must settle only the saved items and exactly the original fee");
            }
            LogUtils.getLogger().info("MKE_CREATE_STONE_QA: eleven real Create stone routes matched their saved outcomes");
            test.succeed();
        });
    }

    private static IItemHandler port(GameTestHelper test, InductionReclaimerTile tile, RelativeSide side) {
        var cap = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(cap != null, "Expected actual sided capabilities");
        return cap;
    }

    private static ItemStack stack(String id, int count) {
        return id == null || count == 0 ? ItemStack.EMPTY
                : new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }

    private static ResourceLocation id(String name) {
        String path = name.equals("tuff") || name.equals("tuff_recycle") ? name + "_create" : name;
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", "integration/create/milling/" + path);
    }

    private record Stone(String recipe, String input, String primary, int chance, String secondary, String shared, String extra) {
    }
}
