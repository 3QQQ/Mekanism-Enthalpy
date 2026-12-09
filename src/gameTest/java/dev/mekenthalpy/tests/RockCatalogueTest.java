package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.recipe.RockMeltingRecipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class RockCatalogueTest {
    private static final String WORK = "mekenthalpy_rock_melting_lines";

    @GameTest(template = "phase2", batch = "rockMeltingCatalogue", timeoutTicks = 305)
    public static void everyMeltUsesNativePortsAndRetainsItsExactPaidWork(GameTestHelper test) {
        var cases = List.of(
                new Melt("rock_melting/cobblestone", Items.COBBLESTONE, Fluids.LAVA, 125, 40_000),
                new Melt("rock_melting/netherrack", Items.NETHERRACK, Fluids.LAVA, 125, 30_000),
                new Melt("portable_fluids/melt_ender_pearl", Items.ENDER_PEARL, EnthalpyFluids.ENDER.get(), 250, 20_000),
                new Melt("portable_fluids/melt_glowstone", Items.GLOWSTONE, EnthalpyFluids.GLOWSTONE.get(), 1_000, 320_000),
                new Melt("portable_fluids/melt_glowstone_dust", Items.GLOWSTONE_DUST, EnthalpyFluids.GLOWSTONE.get(), 250, 80_000),
                new Melt("portable_fluids/melt_redstone_block", Items.REDSTONE_BLOCK, EnthalpyFluids.REDSTONE.get(), 900, 72_000),
                new Melt("portable_fluids/melt_redstone", Items.REDSTONE, EnthalpyFluids.REDSTONE.get(), 100, 8_000),
                new Melt("rock_melting/catalog/stone", Items.STONE, Fluids.LAVA, 1_000, 200_000),
                new Melt("rock_melting/catalog/obsidian", Items.OBSIDIAN, Fluids.LAVA, 1_000, 200_000),
                new Melt("rock_melting/catalog/magma_block", Items.MAGMA_BLOCK, Fluids.LAVA, 1_000, 40_000),
                new Melt("rock_melting/catalog/honey_block", Items.HONEY_BLOCK, EnthalpyFluids.HONEY.get(), 1_000, 2_000),
                new Melt("rock_melting/catalog/ice", Items.ICE, Fluids.WATER, 1_000, 2_000),
                new Melt("rock_melting/catalog/snow_block", Items.SNOW_BLOCK, Fluids.WATER, 500, 800),
                new Melt("rock_melting/catalog/snowball", Items.SNOWBALL, Fluids.WATER, 125, 200));
        var level = test.getLevel();
        var origin = origin(test, 333);
        var charges = new ArrayList<Charge>();
        var tiles = new ArrayList<RockMelterTile>();
        for (int i = 0; i < cases.size(); i++) {
            var sample = cases.get(i);
            var tile = placeMelter(test, origin.offset(2 * (i % 4), 0, 2 * (i / 4)));
            var rule = (RockMeltingRecipe) level.getRecipeManager().byKey(id(sample.path())).orElseThrow().value();
            long charge = 8L * rule.energyPerTick();
            test.assertTrue(rule.input().test(new ItemStack(sample.item()))
                            && (long) rule.ticks() * rule.energyPerTick() == sample.energy()
                            && FluidStack.matches(rule.output(), new FluidStack(sample.fluid(), sample.volume()))
                            && itemPort(test, tile, RelativeSide.LEFT).insertItem(0, new ItemStack(sample.item()), false).isEmpty(),
                    "The native feed and exact authored rule must match " + sample.path());
            tile.energy().setEnergy(charge);
            tiles.add(tile);
            charges.add(new Charge(sample.energy() - charge, rule.energyPerTick()));
        }
        test.runAfterDelay(12, () -> {
            var restored = new ArrayList<RockMelterTile>();
            for (int i = 0; i < cases.size(); i++) {
                var sample = cases.get(i);
                var tile = tiles.get(i);
                var saved = tile.saveWithFullMetadata(level.registryAccess());
                var work = saved.getList(WORK, Tag.TAG_COMPOUND).getCompound(0);
                test.assertTrue(tile.progressTicks(0) == 8 && tile.energy().getEnergy() == 0
                                && itemPort(test, tile, RelativeSide.LEFT).getStackInSlot(0).is(sample.item())
                                && tile.outputTank(0).isEmpty() && work.getString("recipe").equals(id(sample.path()).toString())
                                && work.getLong("cost") == charges.get(i).rate(),
                        "Eight ticks and original fee must be paid without premature material or fluid for " + sample.path());
                var copy = (RockMelterTile) BlockEntity.loadStatic(tile.getBlockPos(), tile.getBlockState(), saved, level.registryAccess());
                level.setBlockEntity(copy);
                test.assertTrue(copy.saveWithoutMetadata(level.registryAccess()).getList(WORK, Tag.TAG_COMPOUND).getCompound(0).equals(work),
                        "All paid work must round-trip");
                restored.add(copy);
                copy.energy().setEnergy(Math.min(copy.energy().getMaxEnergy(), charges.get(i).left()));
            }
            test.runAfterDelay(200, () -> {
                for (int i = 0; i < cases.size(); i++) {
                    var tile = restored.get(i);
                    long remainder = charges.get(i).left() - tile.energy().getMaxEnergy();
                    test.assertTrue(tile.energy().getEnergy() == 0, "The first exact amount of energy must be consumed");
                    if (remainder > 0) {
                        tile.energy().setEnergy(remainder);
                    }
                }
                test.runAfterDelay(52, () -> {
                    for (int i = 0; i < cases.size(); i++) {
                        var tile = restored.get(i);
                        var sample = cases.get(i);
                        var output = level.getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(),
                                RelativeSide.RIGHT.getDirection(tile.getDirection()));
                        test.assertTrue(output != null && FluidStack.matches(output.drain(sample.volume(), FluidAction.EXECUTE),
                                        new FluidStack(sample.fluid(), sample.volume()))
                                        && tile.outputTank(0).isEmpty() && tile.energy().getEnergy() == 0
                                        && itemPort(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                                "Exactly one item, charge and dose must settle through native capabilities for " + sample.path());
                    }
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "reversibleMeltingPipes", timeoutTicks = 195)
    public static void honeyIceAndSnowSurviveARealMechanicalPipeRoundTrip(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 350);
        var plans = List.of(
                new Cycle(Items.HONEY_BLOCK, Items.HONEY_BLOCK, 1, 2_000, 2_000, false),
                new Cycle(Items.ICE, Items.ICE, 1, 2_000, 2_000, false),
                new Cycle(Items.SNOW_BLOCK, Items.SNOWBALL, 4, 800, 1_000, true));
        var melters = new ArrayList<RockMelterTile>();
        var formers = new ArrayList<ColdFormerTile>();
        for (int i = 0; i < plans.size(); i++) {
            var step = plans.get(i);
            var at = pos.east(3 * i);
            var melter = placeMelter(test, at.south(2));
            level.setBlockAndUpdate(at, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            var former = (ColdFormerTile) level.getBlockEntity(at);
            test.assertTrue(itemPort(test, melter, RelativeSide.LEFT).insertItem(0, new ItemStack(step.feed()), false).isEmpty(),
                    "The raw block must enter the native melter port");
            if (step.ball()) {
                test.assertTrue(itemPort(test, former, RelativeSide.LEFT).insertItem(0, EnthalpyItems.BALL_CAST.toStack(), false).isEmpty(),
                        "Snow must use the reusable ball cast");
            }
            configureOutlet(melter, Direction.NORTH);
            level.setBlockAndUpdate(at.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
            melter.energy().setEnergy(step.meltingEnergy());
            former.energy().setEnergy(step.castingEnergy());
            melters.add(melter);
            formers.add(former);
        }
        test.runAfterDelay(148, () -> {
            for (int i = 0; i < plans.size(); i++) {
                var step = plans.get(i);
                var melter = melters.get(i);
                var former = formers.get(i);
                var product = itemPort(test, former, RelativeSide.FRONT).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(product, new ItemStack(step.result(), step.count()))
                                && melter.outputTank(0).isEmpty() && former.liquid().isEmpty()
                                && melter.energy().getEnergy() == 0 && former.energy().getEnergy() == 0
                                && itemPort(test, melter, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                        "The pipe and former must consume one original block and pay for the exact return");
                if (step.ball()) {
                    var grid = CraftingInput.of(2, 2, Collections.nCopies(4, product.copyWithCount(1)));
                    var returned = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow().value()
                            .assemble(grid, level.registryAccess());
                    test.assertTrue(ItemStack.matches(returned, new ItemStack(Items.SNOW_BLOCK))
                                    && former.getInventorySlots(null).getFirst().getStack().is(EnthalpyItems.BALL_CAST.get()),
                            "Four recovered snowballs return only one snow block, and the cast remains");
                }
            }
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "magmaLavaPowerNetwork", timeoutTicks = 1040)
    public static void magmaFeedsTheNativePipeAndAFullDynamoPausesAtTheFirstPaidTick(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 362);
        level.setBlockAndUpdate(pos, CombustionDynamoBlocks.Variant.LAVA.block().defaultBlockState());
        var dynamo = (CombustionDynamoTile) level.getBlockEntity(pos);
        Direction left = RelativeSide.LEFT.getDirection(dynamo.getDirection());
        var source = pos.relative(left, 2);
        var melter = placeMelter(test, source);
        configureOutlet(melter, left.getOpposite());
        level.setBlockAndUpdate(pos.relative(left), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        test.assertTrue(itemPort(test, melter, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.MAGMA_BLOCK), false).isEmpty(),
                "One actual magma block must enter the source machine");
        melter.energy().setEnergy(40_000);
        long original = dynamo.energy().getMaxEnergy() - 80;
        dynamo.energy().setEnergy(original);
        test.runAfterDelay(120, () -> {
            test.assertTrue(melter.energy().getEnergy() == 0 && melter.outputTank(0).isEmpty()
                            && itemPort(test, melter, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                            && dynamo.energy().getEnergy() == dynamo.energy().getMaxEnergy()
                            && dynamo.fuelTank().getFluidAmount() == 875 && dynamo.burnRemaining() == 99,
                    "The magma budget and one item must become 1,000 mB, with only 125 mB paid into the stopped burn");
            var cube = CombustionDynamoIntegrationTest.attachEnergyCube(test, dynamo);
            test.runAfterDelay(855, () -> {
                test.assertTrue(dynamo.fuelTank().isEmpty() && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == 0
                                && cube.getEnergyContainer().getEnergy() == original + 64_000,
                        "The real cable and cube must collect the original buffer and exactly eight fuel batches");
                test.succeed();
            });
        });
    }

    private static RockMelterTile placeMelter(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, RockMelterBlocks.BLOCK.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return (RockMelterTile) level.getBlockEntity(pos);
    }

    private static void configureOutlet(RockMelterTile tile, Direction worldSide) {
        var position = RelativeSide.fromDirections(tile.getDirection(), worldSide);
        var configuration = tile.getConfig().getConfig(TransmissionType.FLUID);
        configuration.setDataType(DataType.OUTPUT, position);
        tile.getConfig().sideChanged(TransmissionType.FLUID, position);
        configuration.setEjecting(true);
    }

    private static IItemHandler itemPort(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Expected native item capability " + side);
        return port;
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", path);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 4, base.getY() + height, chunk.getMinBlockZ() + 4);
    }

    private record Melt(String path, Item item, Fluid fluid, int volume, int energy) {
    }

    private record Charge(long left, int rate) {
    }

    private record Cycle(Item feed, Item result, int count, int meltingEnergy, int castingEnergy, boolean ball) {
    }
}
