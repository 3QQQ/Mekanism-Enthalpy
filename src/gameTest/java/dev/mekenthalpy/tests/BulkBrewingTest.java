package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorBlocks.Variant;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.BulkBrewingRecipe;
import java.util.List;
import java.util.function.Consumer;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class BulkBrewingTest {
    @GameTest(template = "phase2", batch = "brewingFactoryLayout")
    public static void ultimateBrewerKeepsChargeAndReagentSlotsClearOfEveryLane(GameTestHelper test) {
        var tile = place(test, test.absolutePos(new BlockPos(1, 1, 1)), Variant.ULTIMATE_BREWING);
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var menu = FactoryGridLayout.BREWING.createMenu(SolidProcessorBlocks.FACTORY_MENU, 1, player.getInventory(), tile, tile.lineCount());
        var machineSlots = tile.getInventorySlots(null);
        var slots = menu.getInventoryContainerSlots().stream().filter(slot -> machineSlots.contains(slot.getInventorySlot())).toList();
        test.assertTrue(slots.size() == 20, "Nine real input/output pairs, the charger and the shared reagent must all be present");
        for (int i = 0; i < slots.size(); i++) {
            var slot = slots.get(i);
            for (int j = i + 1; j < slots.size(); j++) {
                var next = slots.get(j);
                test.assertTrue(Math.abs(slot.x - next.x) >= 18 || Math.abs(slot.y - next.y) >= 18,
                        "Brewing factory slot borders intersect at " + slot.x + "," + slot.y + " and " + next.x + "," + next.y);
            }
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "bulkBrewing", timeoutTicks = 180)
    public static void aSealPausesPaidBulkWorkInOnlyOneColumn(GameTestHelper test) {
        var tile = place(test, test.absolutePos(new BlockPos(1, 1, 1)), Variant.BASIC_BREWING);
        var input = PotionFluid.dose(new PotionContents(Potions.NIGHT_VISION), 3_000);
        var output = PotionFluid.dose(new PotionContents(Potions.LONG_NIGHT_VISION), 3_000);
        addLiquid(test, tile, input);
        reagent(test, tile, Items.REDSTONE, 3);
        power(test, tile, 21_600);
        var first = tile.getInventorySlots(null).getFirst();
        var seal = EnthalpyItems.SLOT_SEAL.toStack();
        test.runAfterDelay(11, () -> {
            int paid = tile.progressTicks(0);
            test.assertTrue(paid > 0 && first.insertItem(seal, Action.EXECUTE, AutomationType.MANUAL).isEmpty(),
                    "An empty bottle slot can seal a column with bulk work already paid");
            test.runAfterDelay(81, () -> {
                test.assertTrue(tile.progressTicks(0) == paid && tile.progressTicks(1) == 0 && tile.progressTicks(2) == 0
                                && tile.energy().getEnergy() == 7_200 - 90L * paid
                                && FluidStack.matches(tile.liquid().getFluid(), input.copyWithAmount(1_000))
                                && FluidStack.matches(tile.brewedLiquid().getFluid(), output.copyWithAmount(2_000)),
                        "The two open columns must finish while the seal keeps the first column's " + paid + " paid ticks. Actual progress: "
                                + tile.progressTicks(0) + "/" + tile.progressTicks(1) + "/" + tile.progressTicks(2) + ", energy: "
                                + tile.energy().getEnergy() + ", fluid: " + tile.liquid().getFluidAmount() + "/" + tile.brewedLiquid().getFluidAmount());
                test.assertTrue(ItemStack.matches(first.extractItem(1, Action.EXECUTE, AutomationType.MANUAL), seal), "Recover the original seal");
                test.runAfterDelay(82 - paid, () -> {
                    test.assertTrue(tile.progressTicks(0) == 0 && tile.energy().getEnergy() == 0 && tile.liquid().isEmpty()
                                    && tile.getInventorySlots(null).get(3).isEmpty() && FluidStack.matches(tile.brewedLiquid().getFluid(), output),
                            "Reopening must finish the saved batch with only its unpaid energy and last reagent");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "bulkBrewing")
    public static void bulkRecipeMatchesAllEnabledVanillaPotionTransformations(GameTestHelper test) {
        var level = test.getLevel();
        var brewing = level.potionBrewing();
        var recipe = (BulkBrewingRecipe) level.getRecipeManager()
                .byKey(ResourceLocation.fromNamespaceAndPath("mekenthalpy", "bulk_brewing/vanilla")).orElseThrow().value();
        var reagents = BuiltInRegistries.ITEM.stream().map(Item::getDefaultInstance).filter(brewing::isPotionIngredient).toList();
        var potions = level.registryAccess().registryOrThrow(Registries.POTION).holders().toList();
        int transformations = 0;
        for (var potion : potions) {
            var input = potion.equals(Potions.WATER) ? new FluidStack(Fluids.WATER, 1_000)
                    : PotionFluid.dose(new PotionContents(potion), 1_000);
            for (var reagent : reagents) {
                var bottle = PotionContents.createItemStack(Items.POTION, potion);
                var actual = recipe.brew(new BulkBrewingRecipe.Input(input, reagent), level);
                if (brewing.hasPotionMix(bottle, reagent)) {
                    var expected = brewing.mix(reagent, bottle).getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                    test.assertTrue(actual.getAmount() == 1_000 && PotionFluid.contents(actual).equals(expected),
                            "Bulk brewing must preserve the active potion registry result for " + bottle + " and " + reagent);
                    transformations++;
                } else {
                    test.assertTrue(actual.isEmpty(), "A reagent without a valid transformation must not yield liquid");
                }
            }
        }
        test.assertTrue(transformations >= 45
                        && recipe.brew(new BulkBrewingRecipe.Input(PotionFluid.dose(new PotionContents(Potions.HEALING), 1_000),
                            new ItemStack(Items.GUNPOWDER)), level).isEmpty(),
                "Check the full registry and exclude vanilla container-only transformations");
        LogUtils.getLogger().info("MKE_BULK_BREWING_QA: {} enabled potion transformations matched", transformations);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "bulkBrewing", timeoutTicks = 265)
    public static void realMechanicalPipesBrewAndFillFourMatchingBottles(GameTestHelper test) {
        var level = test.getLevel();
        var start = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(start);
        var sourcePos = new BlockPos(chunk.getMinBlockX() + 4, start.getY() + 279, chunk.getMinBlockZ() + 4);
        level.setBlockAndUpdate(sourcePos, BufferBlocks.Variant.FLUIDS.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        var source = (BufferTile) level.getBlockEntity(sourcePos);
        source.tank(0).setStack(new FluidStack(Fluids.WATER, 1_000));
        var fluid = source.getConfig().getConfig(TransmissionType.FLUID);
        fluid.setDataType(DataType.OUTPUT_1, RelativeSide.FRONT);
        source.getConfig().sideChanged(TransmissionType.FLUID, RelativeSide.FRONT);
        fluid.setEjecting(true);

        var base = place(test, sourcePos.east(2), Variant.BREWER);
        var finish = place(test, sourcePos.east(4), Variant.BASIC_BREWING);
        for (var brewer : List.of(base, finish)) {
            brewer.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
            power(test, brewer, 7_200);
        }
        reagent(test, base, Items.NETHER_WART, 1);
        reagent(test, finish, Items.GOLDEN_CARROT, 1);
        var bottlerPos = sourcePos.east(6);
        level.setBlockAndUpdate(bottlerPos, FluidTransposerBlocks.Variant.ADVANCED.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        var bottler = (FluidTransposerTile) level.getBlockEntity(bottlerPos);
        var inlet = items(test, bottler, RelativeSide.LEFT);
        for (int line = 0; line < 4; line++) {
            test.assertTrue(inlet.insertItem(line, new ItemStack(Items.GLASS_BOTTLE), false).isEmpty(),
                    "The normal transposer inlet must accept glass bottles");
        }
        power(test, bottler, 1_600);
        for (int i : List.of(1, 3, 5)) {
            level.setBlockAndUpdate(sourcePos.east(i), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        }
        test.succeedWhen(() -> {
            var outlet = items(test, bottler, RelativeSide.FRONT);
            var expected = PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION);
            for (int i = 0; i < 4; i++) {
                test.assertTrue(ItemStack.matches(outlet.getStackInSlot(i), expected) && inlet.getStackInSlot(i).isEmpty()
                                && bottler.inputTank(i).isEmpty(),
                        "Each actual 250 mB dose must become one matching night vision bottle");
            }
            test.assertTrue(outlet.getStackInSlot(4).isEmpty() && source.tank(0).isEmpty()
                            && base.liquid().isEmpty() && finish.liquid().isEmpty()
                            && base.brewedLiquid().isEmpty() && finish.brewedLiquid().isEmpty()
                            && base.energy().getEnergy() == 0 && finish.energy().getEnergy() == 0
                            && bottler.energy().getEnergy() == 0
                            && base.getInventorySlots(null).get(3).isEmpty() && finish.getInventorySlots(null).get(3).isEmpty(),
                    "One bucket, two individual reagents and exactly 16,000 J must settle into four bottles");
            for (int i : List.of(1, 3, 5)) {
                var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(sourcePos.east(i));
                test.assertTrue(pipe.getTransmitter().getBufferWithFallback().isEmpty(),
                        "Every physical pipe network must have an empty buffer after bottling");
            }
        });
    }

    @GameTest(template = "phase2", batch = "bulkBrewing", timeoutTicks = 150)
    public static void threePaidLanesKeepSeparateProgressAndBothTanksDuringUpgrade(GameTestHelper test) {
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        var tile = place(test, pos, Variant.BASIC_BREWING);
        addLiquid(test, tile, PotionFluid.dose(new PotionContents(Potions.NIGHT_VISION), 3_000));
        reagent(test, tile, Items.REDSTONE, 3);
        var output = PotionFluid.dose(new PotionContents(Potions.LONG_NIGHT_VISION), 24_000);
        tile.brewedLiquid().setStack(output);
        power(test, tile, 2_700);
        test.runAfterDelay(15, () -> {
            test.assertTrue(tile.energy().getEnergy() == 2_700 && tile.progressTicks(0) == 0
                            && tile.liquid().getFluidAmount() == 3_000,
                    "A full outlet must leave all inputs, time and energy intact");
            var front = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
            test.assertTrue(front != null && FluidStack.matches(front.drain(3_000, FluidAction.EXECUTE), output.copyWithAmount(3_000)),
                    "Exactly three bucket spaces must open through the native front outlet");
        });
        test.runAfterDelay(33, () -> {
            Consumer<SolidProcessorTile> verify = loaded -> test.assertTrue(loaded.progressTicks(0) == 10
                            && loaded.progressTicks(1) == 10 && loaded.progressTicks(2) == 10 && loaded.energy().getEnergy() == 0
                            && FluidStack.matches(loaded.liquid().getFluid(),
                                PotionFluid.dose(new PotionContents(Potions.NIGHT_VISION), 3_000))
                            && FluidStack.matches(loaded.brewedLiquid().getFluid(), output.copyWithAmount(21_000))
                            && ItemStack.matches(loaded.getInventorySlots(null).get(3).getStack(), new ItemStack(Items.REDSTONE, 3)),
                    "All three paid batches and both exact-fluid stacks must survive each upgrade and region reload");
            verify.accept(tile);
            var restored = SolidProcessorIntegrationTest.readRegion(test, SolidProcessorIntegrationTest.upgradeAll(test, tile,
                    List.of(Variant.ADVANCED_BREWING, Variant.ELITE_BREWING, Variant.ULTIMATE_BREWING), verify));
            verify.accept(restored);
            test.getLevel().setBlockEntity(restored);
            power(test, restored, 18_900);
            test.runAfterDelay(83, () -> {
                test.assertTrue(FluidStack.matches(restored.brewedLiquid().getFluid(), output) && restored.liquid().isEmpty()
                                && restored.getInventorySlots(null).get(3).isEmpty() && restored.energy().getEnergy() == 0
                                && restored.progressTicks(0) == 0 && restored.progressTicks(1) == 0 && restored.progressTicks(2) == 0,
                        "Resume all original batches with the remaining 70 ticks and exactly three bucket outputs");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "bulkBrewing", timeoutTicks = 90)
    public static void aDatapackCanSetTheExactReagentDoseVolumeAndFee(GameTestHelper test) {
        var tile = place(test, test.absolutePos(new BlockPos(1, 1, 1)), Variant.BREWER);
        addLiquid(test, tile, new FluidStack(Fluids.WATER, 500));
        reagent(test, tile, Items.PAPER, 1);
        power(test, tile, 800);
        test.runAfterDelay(12, () -> {
            test.assertTrue(tile.energy().getEnergy() == 800 && tile.liquid().getFluidAmount() == 500 && tile.progressTicks(0) == 0,
                    "One paper must not start the two-paper data-pack route");
            reagent(test, tile, Items.PAPER, 1);
        });
        test.succeedWhen(() -> test.assertTrue(tile.liquid().isEmpty() && tile.energy().getEnergy() == 0
                        && tile.getInventorySlots(null).get(3).isEmpty()
                        && FluidStack.matches(tile.brewedLiquid().getFluid(), PotionFluid.dose(new PotionContents(Potions.LUCK), 500)),
                "The explicit data-pack recipe must turn both papers and 800 J into exactly 500 mB of matching potion"));
    }

    private static SolidProcessorTile place(GameTestHelper test, BlockPos pos, Variant variant) {
        test.getLevel().setBlockAndUpdate(pos, variant.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        return (SolidProcessorTile) test.getLevel().getBlockEntity(pos);
    }

    private static IItemHandler items(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Expected native item capability " + side);
        return port;
    }

    private static void reagent(GameTestHelper test, SolidProcessorTile tile, Item item, int count) {
        test.assertTrue(items(test, tile, RelativeSide.RIGHT).insertItem(0, new ItemStack(item, count), false).isEmpty(),
                "The right-side reagent port must accept " + item);
    }

    private static void addLiquid(GameTestHelper test, SolidProcessorTile tile, FluidStack stack) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), Direction.WEST);
        test.assertTrue(port != null && port.fill(stack, FluidAction.EXECUTE) == stack.getAmount(),
                "The rear native inlet must accept the full batch");
    }

    private static void power(GameTestHelper test, TileEntityMekanism tile, long joules) {
        var port = test.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, tile.getBlockPos(), Direction.UP);
        int fe = EnergyUnit.FORGE_ENERGY.convertToAsInt(joules);
        test.assertTrue(port != null && port.receiveEnergy(fe, false) == fe, "Supply exact energy from the native top port");
    }
}
