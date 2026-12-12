package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.SolidProcessingRecipe;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FoundationFuelCatalogueTest {
    @GameTest(template = "phase2", batch = "foundationFuelCatalogue", timeoutTicks = 545)
    public static void eightNativeMaterialsMintAndGenerateThroughRealMekTransporters(GameTestHelper test) {
        var values = List.of(new Coin("bronze", 2_500), new Coin("constantan", 3_500), new Coin("electrum", 3_750),
                new Coin("invar", 3_000), new Coin("lead", 3_000), new Coin("nickel", 4_000), new Coin("silver", 3_000), new Coin("tin", 2_000));
        var origin = origin(test, 186);
        var cells = new ArrayList<CoinCell>();
        var level = test.getLevel();
        var die = EnthalpyItems.COIN_DIE.toStack();
        for (int i = 0; i < values.size(); i++) {
            var spec = values.get(i);
            var outputPos = origin.offset((i % 3) * 4 + 2, 0, (i / 3) * 3);
            var dynamo = dynamo(test, outputPos, Variant.COIN);
            var intake = RelativeSide.LEFT.getDirection(dynamo.getDirection());
            var ingotPos = outputPos.relative(intake, 2);
            var direct = press(test, ingotPos, intake.getOpposite(), spec, "ingot", 1, 3, 2_400);
            var nuggets = press(test, ingotPos.above(3), intake.getOpposite(), spec, "nugget", 3, 1, 800);
            direct.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
            level.setBlockAndUpdate(outputPos.relative(intake), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
            dynamo.energy().setEnergy(CombustionDynamoTile.CAPACITY);
            cells.add(new CoinCell(spec, direct, nuggets, dynamo));
        }

        test.runAfterDelay(171, () -> {
            for (var cell : cells) {
                var spec = cell.spec();
                var ingotPress = cell.ingotPress();
                var nuggetPress = cell.nuggetPress();
                var dynamo = cell.dynamo();
                var knownCoin = stack("mekenthalpy:" + spec.metal() + "_coin");
                test.assertTrue(ItemStack.matches(itemPort(test, dynamo, RelativeSide.LEFT).getStackInSlot(0), knownCoin.copyWithCount(3))
                                && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == CombustionDynamoTile.CAPACITY
                                && itemPort(test, ingotPress, RelativeSide.FRONT).getStackInSlot(0).isEmpty(),
                        "A real logistics pipe must deliver three coins of this material while a full dynamo cannot start: " + spec.metal());
                var additional = itemPort(test, nuggetPress, RelativeSide.FRONT).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(additional, knownCoin) && ItemStack.matches(ingotPress.getInventorySlots(null).get(3).getStack(), die)
                                && ItemStack.matches(nuggetPress.getInventorySlots(null).get(3).getStack(), die)
                                && ingotPress.energy().getEnergy() == 0 && nuggetPress.energy().getEnergy() == 0,
                        "One ingot or three nuggets must pay precisely their own press time and retain both dies");
                put(test, dynamo, RelativeSide.LEFT, additional);
                dynamo.energy().setEnergy(0);
            }
            test.runAfterDelay(330, () -> {
                for (var cell : cells) {
                    assertSettled(test, cell.dynamo(), 4L * cell.spec().joules());
                }
                LogUtils.getLogger().info("MKE_FOUNDATION_FUEL_QA: eight real pipe-fed mint lines and sixteen pressing routes settled their exact energy");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "foundationFuelCatalogue", timeoutTicks = 282)
    public static void packagedFoodsGemsAndActualBottledExperienceRunTheirSpecifiedGenerators(GameTestHelper test) {
        var fuels = List.of(new Fuel("mekenthalpy:apple_block", Variant.FOOD, 18_000),
                new Fuel("mekenthalpy:beetroot_block", Variant.FOOD, 4_500), new Fuel("mekenthalpy:carrot_block", Variant.FOOD, 13_500),
                new Fuel("mekenthalpy:potato_block", Variant.FOOD, 4_500), new Fuel("minecraft:dried_kelp_block", Variant.FOOD, 9_000),
                new Fuel("minecraft:cake", Variant.FOOD, 7_200), new Fuel("minecraft:quartz", Variant.GEM, 8_000),
                new Fuel("minecraft:prismarine_shard", Variant.GEM, 8_000),
                new Fuel("mekenthalpy:chocolate_cake", Variant.FOOD, 7_200), new Fuel("mekenthalpy:spice_cake", Variant.FOOD, 14_400));
        var base = origin(test, 200);
        var generators = new ArrayList<CombustionDynamoTile>();
        for (int i = 0; i < fuels.size(); i++) {
            var fuel = fuels.get(i);
            var tile = dynamo(test, base.offset((i % 4) * 3, 0, 2 * (i / 4)), fuel.generator());
            tile.energy().setEnergy(CombustionDynamoTile.CAPACITY);
            put(test, tile, RelativeSide.LEFT, stack(fuel.input()));
            generators.add(tile);
        }
        var level = test.getLevel();
        // Leave a gap after the last generator row so the full buffers cannot discharge into the bottler.
        var bottlingPos = base.south(7);
        level.setBlockAndUpdate(bottlingPos, Attribute.setFacing(FluidTransposerBlocks.Variant.MACHINE.block().defaultBlockState(), Direction.NORTH));
        var bottler = (FluidTransposerTile) level.getBlockEntity(bottlingPos);
        put(test, bottler, RelativeSide.LEFT, new ItemStack(Items.GLASS_BOTTLE));
        var port = level.getCapability(Capabilities.FluidHandler.BLOCK, bottlingPos, Direction.SOUTH);
        test.assertTrue(port != null && port.fill(new FluidStack(ExperienceFluid.SOURCE.get(), 250), FluidAction.EXECUTE) == 250,
                "Supply one measured serving of liquid experience through the real bottling capability");
        bottler.energy().setEnergy(2_000);
        var receiver = dynamo(test, bottlingPos.east(3), Variant.ENCHANTED);
        receiver.energy().setEnergy(CombustionDynamoTile.CAPACITY);
        test.runAfterDelay(49, () -> {
            for (int i = 0; i < generators.size(); i++) {
                var tile = generators.get(i);
                test.assertTrue(ItemStack.matches(itemPort(test, tile, RelativeSide.LEFT).getStackInSlot(0), stack(fuels.get(i).input()))
                                && tile.burnRemaining() == 0,
                        "Full storage must prevent paying for these newly declared fuels");
                tile.energy().setEnergy(0);
            }
            var bottle = itemPort(test, bottler, RelativeSide.FRONT).extractItem(0, 1, false);
            test.assertTrue(bottle.is(Items.EXPERIENCE_BOTTLE) && bottler.inputTank().isEmpty() && bottler.energy().getEnergy() == 0,
                    "The active bottle recipe must spend all 250 mB and 2,000 J to produce one actual vanilla bottle");
            put(test, receiver, RelativeSide.LEFT, bottle);
            test.runAfterDelay(6, () -> {
                test.assertTrue(itemPort(test, receiver, RelativeSide.LEFT).getStackInSlot(0).is(Items.EXPERIENCE_BOTTLE) && receiver.burnRemaining() == 0,
                        "A full disenchantment dynamo must wait with the real bottle intact");
                receiver.energy().setEnergy(0);
            });
            test.runAfterDelay(200, () -> {
                for (int i = 0; i < generators.size(); i++) {
                    assertSettled(test, generators.get(i), fuels.get(i).joules());
                }
                assertSettled(test, receiver, 3_200);
                LogUtils.getLogger().info("MKE_FOUNDATION_FUEL_QA: eight packaged foods, quartz, prismarine and bottled experience produced exact energy");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "foundationFuelCatalogue", timeoutTicks = 286)
    public static void allThreeExistingLiquidFuelsStillUseNativePipesAndLeaveIncompleteDoses(GameTestHelper test) {
        var variants = List.of(new Liquid(EnthalpyFluids.TREE_OIL.get(), 9_600), new Liquid(EnthalpyFluids.REFINED_FUEL.get(), 20_000),
                new Liquid(EnthalpyFluids.CREOSOTE.get(), 4_000));
        var origin = origin(test, 219);
        var level = test.getLevel();
        var tiles = new ArrayList<CombustionDynamoTile>();
        var sources = new ArrayList<TileEntityFluidTank>();
        for (int i = 0; i < variants.size(); i++) {
            var pos = origin.offset(2, 0, 2 * i);
            var tile = dynamo(test, pos, Variant.LIQUID);
            tile.energy().setEnergy(CombustionDynamoTile.CAPACITY);
            var intake = RelativeSide.LEFT.getDirection(tile.getDirection());
            var sourcePos = pos.relative(intake, 2);
            var pipePos = pos.relative(intake);
            level.setBlockAndUpdate(sourcePos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            var source = (TileEntityFluidTank) level.getBlockEntity(sourcePos);
            source.fluidTank.setStack(new FluidStack(variants.get(i).fluid(), 300));
            level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
            var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
            pipe.getTransmitter().setConnectionTypeRaw(intake, ConnectionType.PULL);
            tiles.add(tile);
            sources.add(source);
        }
        test.runAfterDelay(40, () -> {
            for (int i = 0; i < variants.size(); i++) {
                var tile = tiles.get(i);
                test.assertTrue(FluidStack.matches(tile.fuelTank().getFluid(), new FluidStack(variants.get(i).fluid(), 300))
                                && sources.get(i).fluidTank.isEmpty() && tile.burnRemaining() == 0,
                        "Native pipes must deliver the full measure while generator storage is full");
                tile.energy().setEnergy(0);
            }
            test.runAfterDelay(208, () -> {
                for (int i = 0; i < variants.size(); i++) {
                    var tile = tiles.get(i);
                    var plan = variants.get(i);
                    test.assertTrue(tile.energy().getEnergy() == plan.joules() && tile.burnRemaining() == 0
                                    && FluidStack.matches(tile.fuelTank().getFluid(), new FluidStack(plan.fluid(), 50)),
                            "Only two complete 125 mB doses can burn, with exact energy and unused fluid");
                }
                LogUtils.getLogger().info("MKE_FOUNDATION_FUEL_QA: all three default compression fuels use native MEK fluid transport and conserve incomplete doses");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "foundationFallbackFuels", timeoutTicks = 118)
    public static void vanillaFallbacksUseActualFuelFoodEnchantmentsAndSafeContainerReturns(GameTestHelper test) {
        var pos = origin(test, 230);
        var furnaceFuel = dynamo(test, pos, Variant.SOLID);
        var soup = dynamo(test, pos.east(3), Variant.FOOD);
        var explicitStew = dynamo(test, pos.east(6), Variant.FOOD);
        var enchantment = dynamo(test, pos.east(9), Variant.ENCHANTED);
        var registry = test.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        var pickaxe = new ItemStack(Items.IRON_PICKAXE);
        pickaxe.enchant(registry.getHolderOrThrow(Enchantments.UNBREAKING), 3);
        var cursed = new ItemStack(Items.IRON_PICKAXE);
        cursed.enchant(registry.getHolderOrThrow(Enchantments.VANISHING_CURSE), 1);
        test.assertTrue(itemPort(test, furnaceFuel, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.LAVA_BUCKET), false).is(Items.LAVA_BUCKET)
                        && itemPort(test, soup, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.POISONOUS_POTATO), false).is(Items.POISONOUS_POTATO)
                        && itemPort(test, enchantment, RelativeSide.LEFT).insertItem(0, cursed, false).is(Items.IRON_PICKAXE),
                "Dynamic fuel must reject fluid containers, harmful food and items with only a curse");
        put(test, furnaceFuel, RelativeSide.LEFT, new ItemStack(Items.OAK_PLANKS));
        put(test, soup, RelativeSide.LEFT, new ItemStack(Items.BEETROOT_SOUP));
        put(test, explicitStew, RelativeSide.LEFT, new ItemStack(Items.MUSHROOM_STEW));
        put(test, enchantment, RelativeSide.LEFT, pickaxe);
        test.runAfterDelay(106, () -> {
            assertSettled(test, furnaceFuel, 1_480);
            assertSettled(test, soup, 3_000);
            assertSettled(test, explicitStew, 4_000);
            assertSettled(test, enchantment, 8_000);
            test.assertTrue(ItemStack.matches(itemPort(test, soup, RelativeSide.FRONT).getStackInSlot(0), new ItemStack(Items.BOWL))
                            && ItemStack.matches(itemPort(test, explicitStew, RelativeSide.FRONT).getStackInSlot(0), new ItemStack(Items.BOWL)),
                    "The fallback food and explicit stew must both return their original bowl once");
            LogUtils.getLogger().info("MKE_FOUNDATION_FUEL_QA: dynamic furnace, food and enchantment energy and explicit overrides conserved");
            test.succeed();
        });
    }

    private static SolidProcessorTile press(GameTestHelper test, BlockPos pos, Direction facing, Coin coin, String form, int count, int result, int fee) {
        var level = test.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath("mekenthalpy", "pressing/foundation_coins/" + coin.metal() + "_" + form + "_to_coin");
        var recipe = (SolidProcessingRecipe) level.getRecipeManager().byKey(id).orElseThrow().value();
        var accepted = recipe.input().ingredient().getItems();
        test.assertTrue(accepted.length > 0 && recipe.input().count() == count && recipe.primary().getCount() == result
                        && (long) recipe.ticks() * recipe.energyPerTick() == fee,
                "Each native tag must exist and have the intended material and energy quantities: " + id);
        level.setBlockAndUpdate(pos, Attribute.setFacing(SolidProcessorBlocks.Variant.PRESS.block().defaultBlockState(), facing));
        var tile = (SolidProcessorTile) level.getBlockEntity(pos);
        put(test, tile, RelativeSide.LEFT, accepted[0].copyWithCount(count));
        put(test, tile, RelativeSide.RIGHT, EnthalpyItems.COIN_DIE.toStack());
        tile.energy().setEnergy(fee);
        return tile;
    }

    private static CombustionDynamoTile dynamo(GameTestHelper test, BlockPos pos, Variant variant) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, Attribute.setFacing(variant.block().defaultBlockState(), Direction.NORTH));
        return (CombustionDynamoTile) level.getBlockEntity(pos);
    }

    private static void assertSettled(GameTestHelper test, CombustionDynamoTile dynamo, long expected) {
        test.assertTrue(dynamo.energy().getEnergy() == expected && dynamo.burnRemaining() == 0
                        && itemPort(test, dynamo, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                "A complete burn must settle exactly " + expected + " J and debit each fuel once, got " + dynamo.energy().getEnergy());
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 1, base.getY() + height, chunk.getMinBlockZ() + 3);
    }

    private static IItemHandler itemPort(GameTestHelper test, TileEntityMekanism block, RelativeSide side) {
        var cap = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, block.getBlockPos(), side.getDirection(block.getDirection()));
        test.assertTrue(cap != null, "Expected the actual Mekanism side " + side);
        return cap;
    }

    private static void put(GameTestHelper test, TileEntityMekanism tile, RelativeSide side, ItemStack stack) {
        test.assertTrue(itemPort(test, tile, side).insertItem(0, stack, false).isEmpty(), "The native machine must accept " + stack);
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow());
    }

    private record Coin(String metal, int joules) {
    }

    private record CoinCell(Coin spec, SolidProcessorTile ingotPress, SolidProcessorTile nuggetPress, CombustionDynamoTile dynamo) {
    }

    private record Fuel(String input, Variant generator, int joules) {
    }

    private record Liquid(Fluid fluid, int joules) {
    }
}
