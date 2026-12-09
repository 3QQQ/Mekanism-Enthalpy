package dev.mekenthalpy.tests;

import dev.mekenthalpy.crop.CultivationBlocks;
import dev.mekenthalpy.crop.CultivationBlocks.Crop;
import dev.mekenthalpy.crop.CultivationBlocks.Mushroom;
import dev.mekenthalpy.item.CultivationItems;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import java.util.List;
import mekanism.api.RelativeSide;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class CultivationFieldTest {
    private static final BlockPos FIELD = new BlockPos(0, 1, 0);
    private static final BlockPos MACHINE = new BlockPos(2, 1, 2);

    @GameTest(template = "phase2")
    public static void seedForagingUsesAllFourGroundCoverPlantsAndRejectsShearsAndOrphanHalves(GameTestHelper test) {
        var level = test.getLevel();
        var lower = test.absolutePos(FIELD).above(53);
        level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
        int updates = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (var plant : List.of(Blocks.SHORT_GRASS, Blocks.FERN, Blocks.TALL_GRASS, Blocks.LARGE_FERN)) {
            var state = plant.defaultBlockState();
            level.setBlock(lower, state, updates);
            if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                var upperState = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
                level.setBlock(lower.above(), upperState, updates);
                verifySeedLoot(test, upperState, lower.above(), true);
                verifySeedLoot(test, state, lower, true);
                level.setBlock(lower, Blocks.AIR.defaultBlockState(), updates);
                verifySeedLoot(test, upperState, lower.above(), false);
                level.setBlock(lower.above(), Blocks.AIR.defaultBlockState(), updates);
            } else {
                verifySeedLoot(test, state, lower, true);
            }
        }
        test.succeed();
    }

    private static void verifySeedLoot(GameTestHelper test, BlockState state, BlockPos pos, boolean completePlant) {
        var level = test.getLevel();
        var blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var tableId = blockId.withPrefix("blocks/");
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, tableId));
        var bare = foragingLoot(level, pos, state, ItemStack.EMPTY);
        var shears = foragingLoot(level, pos, state, new ItemStack(Items.SHEARS));
        var draw = RandomSource.create(64L);
        var cut = RandomSource.create(64L);
        boolean found = false;
        for (int i = 0; i < 160; i++) {
            found |= table.getRandomItems(bare, draw).stream().anyMatch(CultivationFieldTest::isCultivationSeed);
            test.assertTrue(table.getRandomItems(shears, cut).stream().noneMatch(CultivationFieldTest::isCultivationSeed),
                    "Cutting with the vanilla shear ability must not yield seeds: " + blockId);
        }
        test.assertTrue(found == completePlant, "The survival loot must distinguish standing plants from orphaned halves: "
                + state + ", complete=" + completePlant);
    }

    private static boolean isCultivationSeed(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("mekenthalpy") && id.getPath().endsWith("_seeds");
    }

    private static LootParams foragingLoot(ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        return new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.BLOCK_STATE, state).withParameter(LootContextParams.TOOL, tool)
                .create(LootContextParamSets.BLOCK);
    }

    @GameTest(template = "phase2", timeoutTicks = 125)
    public static void flaxVegetablesAndFirstPerennialsGrowAndFeedTheInfuser(GameTestHelper test) {
        landCrops(test, List.of(Crop.FLAX, Crop.ONION, Crop.RADISH, Crop.SADIROOT,
                Crop.SPINACH, Crop.BELL_PEPPER, Crop.EGGPLANT));
    }

    @GameTest(template = "phase2", timeoutTicks = 125)
    public static void remainingPerennialsProduceAndRegrowWithoutReplanting(GameTestHelper test) {
        landCrops(test, List.of(Crop.GREEN_BEAN, Crop.PEANUT, Crop.STRAWBERRY, Crop.TOMATO,
                Crop.COFFEE, Crop.TEA, Crop.HOPS));
    }

    private static void landCrops(GameTestHelper test, List<Crop> crops) {
        var level = test.getLevel();
        var pos = test.absolutePos(FIELD);
        preparePlot(level, pos);
        test.runAfterDelay(4, () -> {
            var batches = new java.util.ArrayList<Batch>();
            var random = RandomSource.create(90017L);
            for (Crop entry : crops) {
                Item seedItem = CultivationItems.seeds(entry).get();
                Item produce = item(entry.id);
                var crop = (CropBlock) CultivationBlocks.crop(entry).get();
                var seed = BarleyIntegrationTest.wildSeed(test, pos, seedItem);
                BarleyIntegrationTest.plant(test, pos.below(), seed);
                test.assertTrue(level.getBlockState(pos).is(crop) && seed.isEmpty(), "The wild seed must establish " + entry.id);
                var early = drops(level, pos);
                test.assertTrue(count(early, produce) == 0 && count(early, seedItem) == 1,
                        "Unripe crop yields its seed only: " + entry.id);
                grow(level, pos, crop, random);
                test.assertTrue(crop.isMaxAge(level.getBlockState(pos)), "Natural growth must mature " + entry.id);
                if (entry.ordinal() >= Crop.BELL_PEPPER.ordinal()) {
                    harvestPerennial(test, pos, crop, produce, entry == Crop.COFFEE ? 6 : 4);
                    grow(level, pos, crop, random);
                }
                var harvestAt = entry == Crop.FLAX ? pos.above() : pos;
                test.assertTrue(level.getBlockState(harvestAt).is(crop) && level.destroyBlock(harvestAt, true)
                                && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()),
                        "Breaking either harvest shape must clear the crop once: " + entry.id);
                var stacks = collect(level, pos);
                test.assertTrue(count(stacks, produce) == 1 && count(stacks, seedItem) == 2,
                        "Maturity must give one harvest and two seeds: " + entry.id);
                var seedForMachine = stacks.stream().filter(stack -> stack.is(seedItem)).findFirst().orElseThrow().split(1);
                batches.add(new Batch(seedForMachine, new ItemStack(produce), false));
            }
            infuse(test, batches);
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 210)
    public static void allFourResourceMushroomsFruitAndTheFrostMelonResetsItsStem(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(FIELD);
        preparePlot(level, pos);
        test.runAfterDelay(4, () -> {
            var batches = new java.util.ArrayList<Batch>();
            var random = RandomSource.create(6101L);
            for (Mushroom entry : Mushroom.values()) {
                var mushroom = CultivationBlocks.mushroom(entry);
                var spores = CultivationItems.spores(entry);
                level.setBlockAndUpdate(pos.below(), Blocks.MYCELIUM.defaultBlockState());
                test.assertTrue(mushroom.defaultBlockState().canSurvive(level, pos), "The vanilla substrate must still support " + entry.id);
                level.setBlockAndUpdate(pos.below(), CultivationBlocks.FERTILE_SOIL.get().defaultBlockState());
                var seed = spores.toStack();
                BarleyIntegrationTest.plant(test, pos.below(), seed);
                test.assertTrue(seed.isEmpty() && level.getBlockState(pos).is(mushroom)
                                && count(drops(level, pos), spores.get()) == 1,
                        "An immature mushroom must preserve exactly one planted spore: " + entry.id);
                for (int i = 0; i < 250 && level.getBlockState(pos).getValue(BlockStateProperties.AGE_4) < 4; i++) {
                    level.getBlockState(pos).randomTick(level, pos, random);
                }
                var mature = level.getBlockState(pos);
                test.assertTrue(mature.getValue(BlockStateProperties.AGE_4) == 4
                                && (entry == Mushroom.GLOWSTONE ? mature.getLightEmission(level, pos) == 12 : true),
                        "A mushroom must grow on untilled Phyto-Soil and keep its specified light: " + entry.id);
                level.destroyBlock(pos, true);
                var harvested = collect(level, pos);
                test.assertTrue(count(harvested, spores.get()) == 3, "A mature mushroom must return three spores");
                batches.add(new Batch(harvested.getFirst().split(1), spores.toStack(2), true));
            }

            level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
            level.setBlockAndUpdate(pos.below().south(), Blocks.DIRT.defaultBlockState());
            for (var side : Direction.Plane.HORIZONTAL) {
                level.setBlockAndUpdate(pos.relative(side), side == Direction.SOUTH ? Blocks.AIR.defaultBlockState() : Blocks.GLASS.defaultBlockState());
            }
            var seeds = CultivationItems.FROST_MELON_SEEDS.toStack();
            BarleyIntegrationTest.plant(test, pos.below(), seeds);
            for (int i = 0; i < 750 && level.getBlockState(pos).is(CultivationBlocks.FROST_MELON_STEM.get()); i++) {
                level.getBlockState(pos).randomTick(level, pos, random);
            }
            var fruit = pos.south();
            test.assertTrue(level.getBlockState(pos).is(CultivationBlocks.FROST_MELON_ATTACHED.get())
                            && level.getBlockState(fruit).is(CultivationBlocks.FROST_MELON.get()),
                    "An established stem must grow a frost melon onto an adjacent dirt plot");
            level.getBlockState(fruit).randomTick(level, fruit, random);
            test.assertTrue(level.getBlockState(fruit.above()).is(Blocks.SNOW), "The fruit must accumulate a snow layer");
            test.assertTrue(level.destroyBlock(fruit, true), "The grown melon must break");
            int slices = count(collect(level, fruit), CultivationItems.FROST_MELON_SLICE.get());
            test.assertTrue(level.getBlockState(pos).is(CultivationBlocks.FROST_MELON_STEM.get())
                            && level.getBlockState(pos).getValue(StemBlock.AGE) == 7 && slices >= 3 && slices <= 7,
                    "Picking one melon must reset the stem and return the unenchanted yield range. Stem: "
                            + level.getBlockState(pos) + ", slices: " + slices);
            batches.add(new Batch(CultivationItems.FROST_MELON_SEEDS.toStack(), CultivationItems.FROST_MELON_SLICE.toStack(2), false));
            infuse(test, batches);
        });
    }

    private static void infuse(GameTestHelper test, List<Batch> batches) {
        test.setBlock(MACHINE, OrganicInfuserBlocks.Variant.ELITE.block());
        OrganicInfuserTile tile = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var pos = tile.getBlockPos();
        var face = tile.getDirection();
        var seed = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(face));
        var nutrient = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(face));
        var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.BACK.getDirection(face));
        var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(face));
        var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP);
        int charge = 0;
        for (int line = 0; line < batches.size(); line++) {
            var batch = batches.get(line);
            charge += batch.mushroom ? 3840 : 960;
            test.assertTrue(seed.insertItem(line, batch.seed(), false).isEmpty()
                            && nutrient.insertItem(line, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                    "Each crop must fit its own automation input");
        }
        int water = 250 * batches.size();
        test.assertTrue(fluid.fill(new FluidStack(Fluids.WATER, water), FluidAction.EXECUTE) == water
                && energy.receiveEnergy(charge, false) == charge, "Factory must accept exact water and FE charges");
        test.runAfterDelay(batches.getFirst().mushroom ? 165 : 85, () -> {
            for (int line = 0; line < batches.size(); line++) {
                var batch = batches.get(line);
                var extracted = output.extractItem(line, batch.harvest().getCount(), false);
                test.assertTrue(ItemStack.matches(extracted, batch.harvest()) && seed.getStackInSlot(line).isEmpty()
                        && nutrient.getStackInSlot(line).isEmpty() && tile.liquid(line).isEmpty(),
                        "Each lane must return its own product and consume exactly its feed: " + batch.harvest());
            }
            test.assertTrue(tile.energy().getEnergy() == 0, "There must be no unaccounted water or energy");
            test.succeed();
        });
    }

    private static void harvestPerennial(GameTestHelper test, BlockPos pos, CropBlock crop, Item produce, int regrowthAge) {
        var level = test.getLevel();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        try {
            test.assertTrue(player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit).consumesAction()
                            && crop.getAge(level.getBlockState(pos)) == regrowthAge,
                    "A single right-click harvest must reset the live plant's age");
            test.assertTrue(!player.gameMode.useItemOn(player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit).consumesAction(),
                    "The same fruit cannot be harvested twice");
            test.assertTrue(count(collect(level, pos), produce) == 1, "Perennial harvest yields only ripe produce");
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }

    private static void preparePlot(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        level.setBlockAndUpdate(pos.below().east(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(pos.above(3), Blocks.SEA_LANTERN.defaultBlockState());
    }

    private static void grow(ServerLevel level, BlockPos pos, CropBlock crop, RandomSource random) {
        for (int ticks = 0; ticks < 600 && !crop.isMaxAge(level.getBlockState(pos)); ticks++) {
            level.getBlockState(pos).randomTick(level, pos, random);
        }
    }

    private static List<ItemStack> drops(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getDrops(new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY));
    }

    private static List<ItemStack> collect(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).expandTowards(0, 1, 0).inflate(.3)).stream()
                .map(entity -> {
                    var stack = entity.getItem().copy();
                    entity.discard();
                    return stack;
                }).toList();
    }

    private static int count(List<ItemStack> stacks, Item item) {
        return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    static Item item(String path) {
        return BuiltInRegistries.ITEM.getOptional(CultivationBlocks.id(path)).orElseThrow();
    }

    private record Batch(ItemStack seed, ItemStack harvest, boolean mushroom) {
    }
}
