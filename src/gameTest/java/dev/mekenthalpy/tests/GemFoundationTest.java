package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.RelativeSide;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityCrusher;
import mekanism.common.tile.machine.TileEntityEnrichmentChamber;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class GemFoundationTest {
    private static final List<String> GEMS = List.of("ruby", "sapphire");

    @GameTest(template = "phase2", batch = "foundationGems", timeoutTicks = 245)
    public static void lapisChargePowderUsesTheNativeEnrichmentRecipe(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 337);
        level.setBlockAndUpdate(pos, MekanismBlocks.ENRICHMENT_CHAMBER.get().defaultBlockState());
        var enricher = (TileEntityEnrichmentChamber) level.getBlockEntity(pos);
        var grid = CraftingInput.of(2, 1, List.of(new ItemStack(Items.LAPIS_LAZULI), stack("earth_charge", 1)));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
        var dust = recipe.value().assemble(grid, level.registryAccess());
        test.assertTrue(dust.getCount() == 1 && BuiltInRegistries.ITEM.getKey(dust.getItem())
                        .equals(ResourceLocation.parse("mekanism:dust_lapis_lazuli")), "Craft one copy of the existing Mekanism powder");
        enricher.getInventorySlots(null).getFirst().setStack(dust);
        long energy = enricher.getTicksRequired() * enricher.getEnergyContainer().getEnergyPerTick();
        enricher.getEnergyContainer().setEnergy(energy);
        test.runAfterDelay(215, () -> {
            test.assertTrue(enricher.getInventorySlots(null).getFirst().isEmpty()
                            && ItemStack.matches(enricher.getInventorySlots(null).get(1).getStack(), new ItemStack(Items.LAPIS_LAZULI))
                            && enricher.getEnergyContainer().getEnergy() == 0,
                    "The native enrichment step must restore exactly one lapis and settle power");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "foundationGems", timeoutTicks = 655)
    public static void bothNativeGemChainsPreserveDustAndCookingQuantities(GameTestHelper test) {
        var level = test.getLevel();
        var origin = origin(test, 320);
        var sources = new ArrayList<TileEntityEnrichmentChamber>();
        var crushers = new ArrayList<TileEntityCrusher>();
        var finishers = new ArrayList<TileEntityEnrichmentChamber>();
        for (int i = 0; i < GEMS.size(); i++) {
            String gem = GEMS.get(i);
            var location = origin.east(4 * i);
            level.setBlockAndUpdate(location, MekanismBlocks.ENRICHMENT_CHAMBER.get().defaultBlockState());
            level.setBlockAndUpdate(location.south(2), MekanismBlocks.CRUSHER.get().defaultBlockState());
            level.setBlockAndUpdate(location.south(4), MekanismBlocks.ENRICHMENT_CHAMBER.get().defaultBlockState());
            var source = (TileEntityEnrichmentChamber) level.getBlockEntity(location);
            var crusher = (TileEntityCrusher) level.getBlockEntity(location.south(2));
            var finisher = (TileEntityEnrichmentChamber) level.getBlockEntity(location.south(4));
            sources.add(source);
            crushers.add(crusher);
            finishers.add(finisher);
            var ore = stack((i == 0 ? "" : "deepslate_") + gem + "_ore", 1);
            var sample = new SingleRecipeInput(ore);
            var recipes = level.getRecipeManager();
            var smelting = recipes.getRecipeFor(RecipeType.SMELTING, sample, level).orElseThrow().value();
            var blasting = recipes.getRecipeFor(RecipeType.BLASTING, sample, level).orElseThrow().value();
            test.assertTrue(ItemStack.matches(smelting.assemble(sample, level.registryAccess()), stack(gem, 1))
                            && ItemStack.matches(blasting.assemble(sample, level.registryAccess()), stack(gem, 1)),
                    "Both cooking methods must return one gem for " + gem);
            var grid = CraftingInput.of(3, 3, Collections.nCopies(9, stack(gem, 1)));
            var packing = recipes.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value();
            var stored = packing.assemble(grid, level.registryAccess());
            var storageInput = CraftingInput.of(1, 1, List.of(stored));
            var unpacking = recipes.getRecipeFor(RecipeType.CRAFTING, storageInput, level).orElseThrow().value();
            test.assertTrue(ItemStack.matches(stored, stack(gem + "_block", 1))
                            && ItemStack.matches(unpacking.assemble(storageInput, level.registryAccess()), stack(gem, 9)),
                    "The workbench must pack and return exactly nine gems for " + gem);
            source.getInventorySlots(null).getFirst().setStack(ore);
            source.getEnergyContainer().setEnergy(source.getTicksRequired() * source.getEnergyContainer().getEnergyPerTick());
        }

        test.runAfterDelay(211, () -> {
            for (int i = 0; i < GEMS.size(); i++) {
                var source = sources.get(i);
                var crusher = crushers.get(i);
                var nativeProduct = source.getInventorySlots(null).get(1).getStack();
                test.assertTrue(ItemStack.matches(nativeProduct, stack(GEMS.get(i), 2))
                                && source.getInventorySlots(null).getFirst().isEmpty() && source.getEnergyContainer().getEnergy() == 0,
                        "One ore must yield exactly two gems in the native enrichment chamber");
                crusher.getInventorySlots(null).getFirst().setStack(nativeProduct.copyWithCount(1));
                source.getInventorySlots(null).get(1).shrinkStack(1, Action.EXECUTE);
                crusher.getEnergyContainer().setEnergy(crusher.getTicksRequired() * crusher.getEnergyContainer().getEnergyPerTick());
            }
        });
        test.runAfterDelay(420, () -> {
            for (int i = 0; i < GEMS.size(); i++) {
                var crusher = crushers.get(i);
                var finisher = finishers.get(i);
                var produced = crusher.getInventorySlots(null).get(1).getStack();
                test.assertTrue(ItemStack.matches(produced, stack(GEMS.get(i) + "_dust", 1))
                                && crusher.getEnergyContainer().getEnergy() == 0,
                        "Crushing must produce one matching dust from one gem");
                finisher.getInventorySlots(null).getFirst().setStack(produced.copy());
                crusher.getInventorySlots(null).get(1).setEmpty();
                finisher.getEnergyContainer().setEnergy(finisher.getTicksRequired() * finisher.getEnergyContainer().getEnergyPerTick());
            }
        });
        test.runAfterDelay(634, () -> {
            for (int i = 0; i < GEMS.size(); i++) {
                var finisher = finishers.get(i);
                test.assertTrue(ItemStack.matches(finisher.getInventorySlots(null).get(1).getStack(), stack(GEMS.get(i), 1))
                                && finisher.getInventorySlots(null).getFirst().isEmpty() && finisher.getEnergyContainer().getEnergy() == 0,
                        "Dust enrichment must return one gem after consuming the entire prepared charge");
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "foundationGems", timeoutTicks = 177)
    public static void gemRecoveryRestartsAndThePressRetainsItsMolds(GameTestHelper test) {
        var level = test.getLevel();
        var origin = origin(test, 303);
        var recyclers = new ArrayList<InductionReclaimerTile>();
        var packs = new ArrayList<SolidProcessorTile>();
        var gears = new ArrayList<SolidProcessorTile>();
        var samples = new ArrayList<CompoundTag>();
        for (int i = 0; i < GEMS.size(); i++) {
            var at = origin.east(4 * i);
            var name = GEMS.get(i);
            level.setBlockAndUpdate(at, InductionReclaimerBlocks.Variant.MACHINE.block().defaultBlockState());
            var tile = (InductionReclaimerTile) level.getBlockEntity(at);
            test.assertTrue(items(test, tile, RelativeSide.LEFT).insertItem(0, stack(name + "_ore", 1), false).isEmpty(),
                    "Induction must accept both gems through the native ore input");
            tile.energy().setEnergy(800);
            recyclers.add(tile);
            packs.add(press(test, at.south(2), stack(name, 9), "packing_3x3_die", 400));
            gears.add(press(test, at.south(4), stack(name, 4), "gear_die", 2_400));
        }
        test.runAfterDelay(15, () -> {
            for (int i = 0; i < GEMS.size(); i++) {
                var tile = recyclers.get(i);
                var saved = tile.saveWithFullMetadata(level.registryAccess());
                var work = saved.getCompound("mekenthalpy_metal_reclaiming_work");
                test.assertTrue(work.getInt("ticks") == 10 && tile.energy().getEnergy() == 0,
                        "Eight hundred joules must pause the ore at ten paid ticks");
                samples.add(work.getCompound("mineral"));
                var restored = (InductionReclaimerTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(),
                        saved, level.registryAccess());
                level.setBlockEntity(restored);
                test.assertTrue(restored.saveWithoutMetadata(level.registryAccess())
                                .getCompound("mekenthalpy_metal_reclaiming_work").equals(work),
                        "The exact paid sample must round-trip");
                recyclers.set(i, restored);
                restored.energy().setEnergy(5_600);
            }
        });
        test.runAfterDelay(92, () -> {
            var unpackers = new ArrayList<SolidProcessorTile>();
            for (int i = 0; i < GEMS.size(); i++) {
                var name = GEMS.get(i);
                var reclaimer = recyclers.get(i);
                var main = items(test, reclaimer, RelativeSide.FRONT).getStackInSlot(0);
                var sampled = samples.get(i);
                var tailings = reclaimer.getInventorySlots(null).getLast().getStack();
                test.assertTrue(ItemStack.matches(main, stack(name, sampled.getInt("primary")))
                                && main.getCount() >= 1 && main.getCount() <= 2
                                && ItemStack.matches(tailings, stack("rich_slag", sampled.getBoolean("tailings") ? 1 : 0))
                                && reclaimer.energy().getEnergy() == 0
                                && reclaimer.saveWithoutMetadata(level.registryAccess()).getInt("mekenthalpy_device_experience_hundredths") == 50,
                        "Induction must deliver the sampled gem quantity and the base experience for one ore");
                var gear = gears.get(i);
                var pack = packs.get(i);
                test.assertTrue(ItemStack.matches(items(test, gear, RelativeSide.FRONT).getStackInSlot(0), stack(name + "_gear", 1))
                                && ItemStack.matches(gear.getInventorySlots(null).get(3).getStack(), stack("gear_die", 1))
                                && gear.energy().getEnergy() == 0
                                && ItemStack.matches(pack.getInventorySlots(null).get(3).getStack(), stack("packing_3x3_die", 1))
                                && pack.energy().getEnergy() == 0,
                        "Press gearing and packing must consume the recipe amounts and leave their tools intact");
                var block = items(test, pack, RelativeSide.FRONT).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(block, stack(name + "_block", 1)), "The press must produce the matching storage block");
                unpackers.add(press(test, origin.east(4 * i).south(6), block, "unpacking_die", 400));
            }
            test.runAfterDelay(26, () -> {
                for (int i = 0; i < GEMS.size(); i++) {
                    var unpacker = unpackers.get(i);
                    test.assertTrue(ItemStack.matches(items(test, unpacker, RelativeSide.FRONT).getStackInSlot(0), stack(GEMS.get(i), 9))
                                    && ItemStack.matches(unpacker.getInventorySlots(null).get(3).getStack(), stack("unpacking_die", 1))
                                    && unpacker.energy().getEnergy() == 0,
                            "The unpacking die must restore exactly the original nine gems and remain reusable");
                }
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "foundationGems", timeoutTicks = 237)
    public static void gemDynamoSendsExactEnergyFromBothGemsThroughAnActualMekCable(GameTestHelper test) {
        var pos = new BlockPos(1, 1, 1);
        test.setBlock(pos, CombustionDynamoBlocks.Variant.GEM.block());
        CombustionDynamoTile tile = test.getBlockEntity(pos);
        var inlet = items(test, tile, RelativeSide.LEFT);
        var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, tile);
        test.assertTrue(inlet.insertItem(0, stack("ruby", 1), false).isEmpty(), "The targeted fuel port must accept ruby");
        test.runAfterDelay(109, () -> {
            test.assertTrue(cube.getEnergyContainer().getEnergy() == 12_800L && tile.burnRemaining() == 0,
                    "Ruby must transfer exactly 12,800 J as a single consumed fuel");
            test.assertTrue(inlet.insertItem(0, stack("sapphire", 1), false).isEmpty(), "The same port must accept sapphire");
        });
        test.runAfterDelay(220, () -> {
            test.assertTrue(cube.getEnergyContainer().getEnergy() == 25_600L && tile.burnRemaining() == 0
                            && inlet.getStackInSlot(0).isEmpty() && tile.energy().getEnergy() == 0,
                    "Both fuels must be fully consumed with no residual or duplicate power");
            test.succeed();
        });
    }

    private static SolidProcessorTile press(GameTestHelper test, BlockPos pos, ItemStack input, String mold, long charge) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, SolidProcessorBlocks.Variant.PRESS.block().defaultBlockState());
        var tile = (SolidProcessorTile) level.getBlockEntity(pos);
        test.assertTrue(items(test, tile, RelativeSide.LEFT).insertItem(0, input, false).isEmpty()
                        && items(test, tile, RelativeSide.RIGHT).insertItem(0, stack(mold, 1), false).isEmpty(),
                "The press must accept the raw material and die at normal sided ports");
        tile.energy().setEnergy(charge);
        return tile;
    }

    private static IItemHandler items(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Missing native item port " + side);
        return port;
    }

    private static ItemStack stack(String name, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("mekenthalpy", name)).orElseThrow(), count);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var reference = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(reference);
        return new BlockPos(chunk.getMinBlockX() + 4, reference.getY() + height, chunk.getMinBlockZ() + 4);
    }
}
