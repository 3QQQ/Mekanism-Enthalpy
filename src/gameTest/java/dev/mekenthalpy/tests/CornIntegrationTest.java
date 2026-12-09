package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.CornCrop;
import dev.mekenthalpy.crop.EnthalpyCrops;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import java.util.List;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class CornIntegrationTest {
    private static final BlockPos FIELD = new BlockPos(0, 1, 0);
    private static final BlockPos INFUSER = new BlockPos(2, 1, 1);
    private static final BlockPos OVEN = new BlockPos(2, 1, 2);
    private static final BlockPos DYNAMO = new BlockPos(1, 1, 2);

    @GameTest(template = "phase2", timeoutTicks = 320)
    public static void tallCornHarvestFeedsTheInfuserSmokerAndFoodDynamo(GameTestHelper test) {
        var field = prepare(test);
        var level = test.getLevel();
        var crop = EnthalpyCrops.CORN.get();
        var seed = BarleyIntegrationTest.wildSeed(test, field, EnthalpyItems.CORN_SEEDS.get());
        level.setBlockAndUpdate(field.above(), Blocks.STONE.defaultBlockState());
        test.runAfterDelay(4, () -> {
            BarleyIntegrationTest.plant(test, field.below(), seed);
            test.assertTrue(seed.isEmpty() && level.getBlockState(field).is(crop),
                    "The short-grass seed must plant normally before the crop needs headroom");
            var random = RandomSource.create(1220);
            for (int tries = 0; tries < 300; tries++) {
                level.getBlockState(field).randomTick(level, field, random);
            }
            var growing = level.getBlockState(field);
            test.assertTrue(crop.getAge(growing) == CornCrop.TALL_AGE - 1 && level.getBlockState(field.above()).is(Blocks.STONE)
                            && !crop.isValidBonemealTarget(level, field, growing),
                    "Corn must wait for vertical space before growing its upper half");
            level.setBlockAndUpdate(field.above(), Blocks.AIR.defaultBlockState());
            growTo(test, crop, field, crop.getMaxAge());
            assertPair(test, crop, field, crop.getMaxAge());
            test.assertTrue(level.destroyBlock(field.above(), true) && level.getBlockState(field).isAir()
                            && level.getBlockState(field.above()).isAir(),
                    "Harvesting the upper half must remove both halves of the actual plant");
            var drops = drops(test, field);
            assertHarvest(test, drops);
            var seedDrop = drops.stream().filter(entity -> entity.getItem().is(EnthalpyItems.CORN_SEEDS.get())).findFirst().orElseThrow();

            test.setBlock(INFUSER, OrganicInfuserBlocks.Variant.MACHINE.block());
            OrganicInfuserTile infuser = test.getBlockEntity(INFUSER);
            BarleyIntegrationTest.supply(test, infuser, seedDrop.getItem().split(1), 1);
            test.runAfterDelay(87, () -> {
                var slots = infuser.getInventorySlots(null);
                var port = level.getCapability(Capabilities.ItemHandler.BLOCK, infuser.getBlockPos(),
                        RelativeSide.FRONT.getDirection(infuser.getDirection()));
                var corn = port == null ? ItemStack.EMPTY : port.extractItem(0, 1, false);
                test.assertTrue(ItemStack.matches(corn, EnthalpyItems.CORN.toStack()) && slots.getFirst().isEmpty() && slots.get(1).isEmpty()
                                && infuser.liquid().isEmpty() && infuser.energy().getEnergy() == 0,
                        "A harvested seed through the actual infuser must settle one corn with exact charges");
                assertCookingRecipes(test, corn);
                test.setBlock(OVEN, Blocks.SMOKER);
                SmokerBlockEntity smoker = test.getBlockEntity(OVEN);
                smoker.setItem(0, corn);
                smoker.setItem(1, new ItemStack(Items.CHARCOAL));
                test.runAfterDelay(107, () -> {
                    var roast = smoker.removeItem(2, 1);
                    test.assertTrue(ItemStack.matches(roast, EnthalpyItems.ROASTED_CORN.toStack()) && smoker.getItem(0).isEmpty(),
                            "The native smoker must cook the real corn produced by the infuser");
                    eatRoast(test, roast.copy());
                    test.setBlock(DYNAMO, CombustionDynamoBlocks.Variant.FOOD.block());
                    CombustionDynamoTile dynamo = test.getBlockEntity(DYNAMO);
                    var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, dynamo.getBlockPos(),
                            RelativeSide.LEFT.getDirection(dynamo.getDirection()));
                    test.assertTrue(feed != null && feed.insertItem(0, roast, false).isEmpty(),
                            "The actual roasted item must be accepted by the native dynamo feed");
                    test.runAfterDelay(85, () -> {
                        test.assertTrue(feed.getStackInSlot(0).isEmpty() && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == 3_200,
                                "Roasted corn must contribute exactly 3200 J");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 80)
    public static void fertilizingTheUpperHalfAndHarvestingTheBaseKeepThePairConsistent(GameTestHelper test) {
        var field = prepare(test);
        var level = test.getLevel();
        var crop = EnthalpyCrops.CORN.get();
        test.runAfterDelay(4, () -> {
            BarleyIntegrationTest.plant(test, field.below(), EnthalpyItems.CORN_SEEDS.toStack());
            growTo(test, crop, field, CornCrop.TALL_AGE);
            assertPair(test, crop, field, CornCrop.TALL_AGE);
            var top = field.above();
            var state = level.getBlockState(top);
            test.assertTrue(crop.isValidBonemealTarget(level, top, state), "An immature upper half must accept bone meal");
            crop.growCrops(level, top, state);
            int fertilized = crop.getAge(level.getBlockState(field));
            test.assertTrue(fertilized > CornCrop.TALL_AGE, "Bone meal on the upper half must advance the lower half");
            assertPair(test, crop, field, fertilized);
            growTo(test, crop, field, crop.getMaxAge());
            test.assertTrue(level.destroyBlock(field, true) && level.getBlockState(top).isAir(),
                    "Harvesting the lower half must clear the upper half");
            var loot = drops(test, field);
            assertHarvest(test, loot);
            loot.forEach(ItemEntity::discard);
            BarleyIntegrationTest.plant(test, field.below(), EnthalpyItems.CORN_SEEDS.toStack());
            growTo(test, crop, field, CornCrop.TALL_AGE);
            level.setBlockAndUpdate(field.below(), Blocks.DIRT.defaultBlockState());
            test.assertTrue(level.getBlockState(field).isAir() && level.getBlockState(top).isAir(),
                    "Losing the farmland must leave neither half behind");
            test.succeed();
        });
    }

    private static BlockPos prepare(GameTestHelper test) {
        var level = test.getLevel();
        var field = test.absolutePos(FIELD);
        level.setBlockAndUpdate(field.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        level.setBlockAndUpdate(field.below().east(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(field.east(), Blocks.SEA_LANTERN.defaultBlockState());
        return field;
    }

    private static void growTo(GameTestHelper test, CornCrop crop, BlockPos field, int age) {
        var level = test.getLevel();
        var random = RandomSource.create(2194);
        for (int tries = 0; tries < 450 && crop.getAge(level.getBlockState(field)) < age; tries++) {
            level.getBlockState(field).randomTick(level, field, random);
        }
        test.assertTrue(crop.getAge(level.getBlockState(field)) == age, "The native tick path must grow corn to " + age);
    }

    private static void assertPair(GameTestHelper test, CornCrop crop, BlockPos field, int age) {
        var low = test.getLevel().getBlockState(field);
        var high = test.getLevel().getBlockState(field.above());
        test.assertTrue(low.is(crop) && high.is(crop)
                        && low.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                        && high.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                        && crop.getAge(low) == age && crop.getAge(high) == age,
                "The tall crop must keep its two halves at the same age");
    }

    private static List<ItemEntity> drops(GameTestHelper test, BlockPos field) {
        return test.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(field).expandTowards(0, 1, 0).inflate(0.45));
    }

    private static void assertHarvest(GameTestHelper test, List<ItemEntity> crops) {
        test.assertTrue(crops.stream().filter(item -> item.getItem().is(EnthalpyItems.CORN.get())).mapToInt(item -> item.getItem().getCount()).sum() == 1
                        && crops.stream().filter(item -> item.getItem().is(EnthalpyItems.CORN_SEEDS.get())).mapToInt(item -> item.getItem().getCount()).sum() == 2,
                "Destroying either half must yield exactly one corn and two seeds");
    }

    private static void assertCookingRecipes(GameTestHelper test, ItemStack corn) {
        ServerLevel level = test.getLevel();
        for (var type : List.of(RecipeType.SMELTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING)) {
            var input = new SingleRecipeInput(corn);
            var recipe = level.getRecipeManager().getRecipeFor(type, input, level).orElseThrow();
            test.assertTrue(recipe.id().getNamespace().equals("mekenthalpy")
                            && ItemStack.matches(recipe.value().assemble(input, level.registryAccess()), EnthalpyItems.ROASTED_CORN.toStack()),
                    "Each native cooking type must map to roasted corn. Type " + type + ", recipe " + recipe.id());
        }
    }

    @SuppressWarnings("removal")
    private static void eatRoast(GameTestHelper test, ItemStack corn) {
        var level = test.getLevel();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            player.setGameMode(GameType.SURVIVAL);
            player.getFoodData().setFoodLevel(10);
            var result = corn.finishUsingItem(level, player);
            test.assertTrue(result.isEmpty() && player.getFoodData().getFoodLevel() == 15,
                    "Roasted corn must be edible once and restore five hunger points");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }
}
