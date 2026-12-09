package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.ArborealExtractorBlock;
import dev.mekenthalpy.machine.ArborealExtractorTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.recipe.ReclaimingSawingRecipe;
import dev.mekenthalpy.recipe.TreeExtractingRecipe;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpycreateqa")
@PrefixGameTestTemplate(false)
public final class BiomesOPlentyIntegrationTest {
    private static final String PROVIDER = "biomesoplenty";
    private static final List<String> WOODS = List.of("dead", "fir", "hellbark", "jacaranda", "magic", "mahogany", "palm",
            "redwood", "umbran", "willow", "empyreal", "maple", "pine");
    private static final List<String> FLOWERS = List.of("blue_hydrangea", "burning_blossom", "glowflower", "glowshroom",
            "goldenrod", "lavender", "orange_cosmos", "pink_daffodil", "pink_hibiscus", "rose", "toadstool", "violet",
            "wildflower", "wilted_lily");
    private static final List<String> TREE_ROUTES = List.of("fir", "flowering_oak", "hellbark", "jacaranda", "magic",
            "mahogany", "orange_maple", "origin", "palm", "rainbow_birch", "red_maple", "redwood", "snowblossom",
            "umbran", "willow", "yellow_maple", "cypress", "empyreal", "pine");
    private static final Map<String, String> SHARED_LOGS = Map.of("flowering_oak", "minecraft:oak_log",
            "origin", "minecraft:oak_log", "rainbow_birch", "minecraft:birch_log", "snowblossom", "minecraft:cherry_log",
            "cypress", "minecraft:spruce_log", "orange_maple", "biomesoplenty:maple_log",
            "red_maple", "biomesoplenty:maple_log", "yellow_maple", "biomesoplenty:maple_log");

    @GameTest(template = "phase2", batch = "biomesCultivation", timeoutTicks = 125)
    public static void allCulturesRunWithTheActualPlantsAndRestoreTreeSamples(GameTestHelper test) {
        var plants = new ArrayList<>(FLOWERS);
        plants.add("dead");
        plants.addAll(TREE_ROUTES);
        if (!present(test, "cultivation", plants)) {
            return;
        }

        var level = test.getLevel();
        var origin = origin(test, 258);
        var runs = new ArrayList<Culture>();
        var samples = new ArrayList<Integer>();
        for (int i = 0; i < plants.size(); i++) {
            String name = plants.get(i);
            boolean tree = !FLOWERS.contains(name);
            boolean mushroom = name.equals("glowshroom") || name.equals("toadstool");
            int water = tree ? 750 : mushroom ? 375 : 250;
            int cost = tree ? 72 : mushroom ? 15 : 30;
            var seed = stack(own(tree ? name + "_sapling" : name), 1);
            var harvest = stack(tree ? log(name) : own(name), tree ? 9 : 2);
            var pos = origin.offset(i % 7, 0, i / 7);
            level.setBlockAndUpdate(pos, OrganicInfuserBlocks.Variant.MACHINE.block().defaultBlockState());
            var tile = (OrganicInfuserTile) level.getBlockEntity(pos);
            var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos,
                    RelativeSide.BACK.getDirection(tile.getDirection()));
            test.assertTrue(fluid != null && fluid.fill(new FluidStack(Fluids.WATER, water), FluidAction.EXECUTE) == water
                            && port(test, tile, RelativeSide.LEFT).insertItem(0, seed, false).isEmpty()
                            && port(test, tile, RelativeSide.RIGHT).insertItem(0, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                    "Unable to load the actual culture " + name);
            tile.energy().setEnergy(8L * cost);
            runs.add(new Culture(name, tree, pos, harvest, seed, cost));
        }
        test.runAfterDelay(12, () -> {
            for (var run : runs) {
                var tile = (OrganicInfuserTile) level.getBlockEntity(run.pos());
                test.assertTrue(tile.progressTicks() == 8 && tile.energy().getEnergy() == 0
                                && port(test, tile, RelativeSide.FRONT).getStackInSlot(0).isEmpty(),
                        "Eight paid ticks must leave the input uncommitted for " + run.name());
                if (run.tree()) {
                    String key = "mekenthalpy_organic_infusing_work";
                    var saved = tile.saveWithFullMetadata(level.registryAccess());
                    var work = saved.getCompound(key);
                    var sample = work.getCompound("sample");
                    test.assertTrue(work.getString("recipe").equals(id("cultivation", run.name()).toString())
                                    && sample.getInt("harvest") == 9 && sample.getInt("seed_return") >= 1
                                    && sample.getInt("seed_return") <= 2, "Invalid paid tree sample for " + run.name());
                    tile = (OrganicInfuserTile) BlockEntity.loadStatic(run.pos(), tile.getBlockState(), saved, level.registryAccess());
                    level.setBlockEntity(tile);
                    test.assertTrue(tile.saveWithoutMetadata(level.registryAccess()).getCompound(key).equals(work),
                            "Paid cultivation must round-trip for " + run.name());
                    samples.add(sample.getInt("seed_return"));
                } else {
                    samples.add(0);
                }
                tile.energy().setEnergy(72L * run.cost());
            }
        });
        test.runAfterDelay(99, () -> {
            for (int i = 0; i < runs.size(); i++) {
                var run = runs.get(i);
                var tile = (OrganicInfuserTile) level.getBlockEntity(run.pos());
                var outputs = port(test, tile, RelativeSide.FRONT);
                test.assertTrue(ItemStack.matches(outputs.getStackInSlot(0), run.harvest())
                                && ItemStack.matches(outputs.getStackInSlot(1), run.seed().copyWithCount(samples.get(i)))
                                && port(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty()
                                && tile.liquid().isEmpty() && tile.energy().getEnergy() == 0,
                        "Incorrect final crop, seed or resources for " + run.name());
            }
            LogUtils.getLogger().info("MKE_BOP_QA: settled {} actual cultures and restored all 20 paid tree samples", runs.size());
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "biomesSawing", timeoutTicks = 260)
    public static void nativeMekanismSawsEveryProviderWoodWithExactBatchCost(GameTestHelper test) {
        if (!present(test, "sawing", WOODS)) {
            return;
        }
        var level = test.getLevel();
        var origin = origin(test, 263);
        var mills = new ArrayList<TileEntityPrecisionSawmill>();
        for (int i = 0; i < WOODS.size(); i++) {
            String wood = WOODS.get(i);
            var pos = origin.offset(i % 6, 0, i / 6);
            level.setBlockAndUpdate(pos, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
            var mill = (TileEntityPrecisionSawmill) level.getBlockEntity(pos);
            String log = wood.equals("maple") ? "stripped_maple_log" : wood + "_log";
            var input = stack(own(log), 1);
            var recipe = (ReclaimingSawingRecipe) level.getRecipeManager().byKey(id("sawing", wood)).orElseThrow().value();
            test.assertTrue(recipe.test(input), "The provider's log tag must contain " + log);
            mill.getInventorySlots(null).getFirst().setStack(input);
            var energy = mill.getEnergyContainer();
            energy.setEnergy((long) mill.getTicksRequired() * energy.getEnergyPerTick());
            mills.add(mill);
        }
        var boatPos = origin.offset(0, 0, 3);
        level.setBlockAndUpdate(boatPos, MekanismBlocks.PRECISION_SAWMILL.get().defaultBlockState());
        var boatMill = (TileEntityPrecisionSawmill) level.getBlockEntity(boatPos);
        boatMill.getInventorySlots(null).getFirst().setStack(stack(own("dead_chest_boat"), 1));
        var boatEnergy = boatMill.getEnergyContainer();
        boatEnergy.setEnergy((long) boatMill.getTicksRequired() * boatEnergy.getEnergyPerTick());
        test.succeedWhen(() -> {
            for (int i = 0; i < mills.size(); i++) {
                String wood = WOODS.get(i);
                var mill = mills.get(i);
                var slots = mill.getInventorySlots(null);
                int dust = slots.get(2).getStack().getCount();
                test.assertTrue(slots.getFirst().isEmpty() && ItemStack.matches(slots.get(1).getStack(), stack(own(wood + "_planks"), 6))
                                && slots.get(2).getStack().is(MekanismItems.SAWDUST.get()) && dust >= 1 && dust <= 2
                                && mill.getEnergyContainer().getEnergy() == 0,
                        wood + " input " + slots.getFirst().getStack() + ", output " + slots.get(1).getStack() + ", sawdust "
                                + slots.get(2).getStack() + ", energy " + mill.getEnergyContainer().getEnergy()
                                + ", progress " + mill.getSavedOperatingTicks(0) + "/" + mill.getTicksRequired());
            }
            var boatSlots = boatMill.getInventorySlots(null);
            test.assertTrue(boatSlots.getFirst().isEmpty() && ItemStack.matches(boatSlots.get(1).getStack(), stack(own("dead_boat"), 1))
                            && ItemStack.matches(boatSlots.get(2).getStack(), new ItemStack(Items.CHEST))
                            && boatEnergy.getEnergy() == 0, "Native boat recovery must still settle its original products and cost");
            LogUtils.getLogger().info("MKE_BOP_QA: sawed {} original log families on native Mekanism machines", mills.size());
        });
    }

    @GameTest(template = "phase2", batch = "biomesTapping", timeoutTicks = 690)
    public static void actualTreeBlocksTapOnTheirOwnSoilsAndExportExactDoses(GameTestHelper test) {
        if (!present(test, "tapping", TREE_ROUTES)) {
            return;
        }
        var level = test.getLevel();
        var origin = origin(test, 74);
        var taps = new ArrayList<Tap>();
        for (int i = 0; i < TREE_ROUTES.size(); i++) {
            String name = TREE_ROUTES.get(i);
            var root = origin.offset((i % 2) * 7, (i / 4) * 38, (i / 2 % 2) * 8);
            var soil = switch (name) {
                case "hellbark" -> Blocks.NETHERRACK;
                case "palm" -> block(own("white_sand"));
                case "empyreal" -> block(own("unmapped_end_stone"));
                default -> Blocks.DIRT;
            };
            level.setBlockAndUpdate(root.below(2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(root.below(), soil.defaultBlockState());
            var recipe = (TreeExtractingRecipe) level.getRecipeManager().byKey(id("tapping", name)).orElseThrow().value();
            if (name.equals("red_maple")) {
                var feature = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                        .get(ResourceLocation.parse(own("red_maple_tree")));
                test.assertTrue(feature != null && feature.place(level, level.getChunkSource().getGenerator(), RandomSource.create(27), root),
                        "The provider's own red maple feature must grow in the test");
            } else {
                int height = name.equals("redwood") || name.equals("fir") ? 25 : recipe.height();
                var logState = block(log(name)).defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
                for (int y = 0; y < height; y++) {
                    level.setBlock(root.above(y), logState, Block.UPDATE_CLIENTS);
                }
                var leaves = block(own(name + "_leaves")).defaultBlockState()
                        .setValue(BlockStateProperties.PERSISTENT, false).setValue(BlockStateProperties.DISTANCE, 1);
                var crown = root.above(height - 1);
                for (var leaf : BlockPos.betweenClosed(crown.offset(-1, 0, -1), crown.offset(1, 0, 1))) {
                    if (!leaf.equals(crown)) {
                        level.setBlock(leaf, leaves, Block.UPDATE_CLIENTS);
                    }
                }
            }
            var pos = root.west();
            level.setBlockAndUpdate(pos, ArborealExtractorBlock.BLOCK.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
            var tile = (ArborealExtractorTile) level.getBlockEntity(pos);
            var destination = name.equals("red_maple") ? connectTank(test, pos) : null;
            taps.add(new Tap(name, tile, destination));
        }
        test.runAfterDelay(350, () -> {
            for (var tap : taps) {
                if (tap.name().equals("hellbark")) {
                    test.assertTrue(tap.tile().tank().isEmpty(), "The slower Hellbark dose must not be paid early");
                    continue;
                }
                int amount = switch (tap.name()) {
                    case "red_maple" -> 30;
                    case "redwood", "pine" -> 20;
                    default -> 15;
                };
                String fluid = List.of("red_maple", "yellow_maple", "rainbow_birch").contains(tap.name()) ? "sap" : "resin";
                var expected = BuiltInRegistries.FLUID.get(ResourceLocation.fromNamespaceAndPath("mekenthalpy", fluid));
                var result = tap.destination() == null ? tap.tile().tank().getFluid() : tap.destination().fluidTank.getFluid();
                test.assertTrue(FluidStack.matches(result, new FluidStack(expected, amount)),
                        "Wrong first tree liquid from " + tap.name() + ": " + result);
                if (tap.destination() != null) {
                    test.assertTrue(tap.tile().tank().isEmpty(), "The actual MEK pipe must deliver the entire maple dose");
                }
            }
        });
        test.runAfterDelay(650, () -> {
            var hellbark = taps.stream().filter(tap -> tap.name().equals("hellbark")).findFirst().orElseThrow();
            test.assertTrue(FluidStack.matches(hellbark.tile().tank().getFluid(), new FluidStack(Fluids.LAVA, 10)),
                    "One Hellbark harvest must settle exactly 10 mB of lava on netherrack");
            LogUtils.getLogger().info("MKE_BOP_QA: all {} canopy routes settled, including real grown maple through a MEK pipe", taps.size());
            test.succeed();
        });
    }

    private static boolean present(GameTestHelper test, String group, List<String> names) {
        boolean loaded = ModList.get().isLoaded(PROVIDER);
        for (String name : names) {
            var recipe = id(group, name);
            test.assertTrue(test.getLevel().getRecipeManager().byKey(recipe).isPresent() == loaded,
                    "Incorrect provider gate for " + recipe);
        }
        if (!loaded) {
            test.succeed();
        }
        return loaded;
    }

    private static TileEntityFluidTank connectTank(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        var pipePos = pos.west();
        var tankPos = pipePos.west();
        level.setBlockAndUpdate(tankPos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
        pipe.getTransmitter().setConnectionTypeRaw(Direction.EAST, ConnectionType.PULL);
        pipe.getTransmitter().onModeChange(Direction.EAST);
        pipe.getTransmitter().refreshConnections();
        return (TileEntityFluidTank) level.getBlockEntity(tankPos);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 4, base.getY() + height, chunk.getMinBlockZ() + 4);
    }

    private static IItemHandler port(GameTestHelper test, OrganicInfuserTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "The native item port must exist on " + side);
        return handler;
    }

    private static String own(String path) {
        return PROVIDER + ":" + path;
    }

    private static String log(String name) {
        return SHARED_LOGS.getOrDefault(name, own(name + "_log"));
    }

    private static ResourceLocation id(String group, String name) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", "integration/biomesoplenty/" + group + "/" + name);
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private record Culture(String name, boolean tree, BlockPos pos, ItemStack harvest, ItemStack seed, int cost) {
    }

    private record Tap(String name, ArborealExtractorTile tile, TileEntityFluidTank destination) {
    }
}
