package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.machine.ArborealExtractorBlock;
import dev.mekenthalpy.machine.ArborealExtractorTile;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.material.OrganicResources;
import dev.mekenthalpy.material.Rubberwood;
import dev.mekenthalpy.material.RubberwoodBoatType;
import java.util.List;
import java.util.Set;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class OrganicResourcesIntegrationTest {
    private static final BlockPos SITE = new BlockPos(1, 1, 1);
    private static final BlockPos ROOT = SITE.west().above();

    @GameTest(template = "phase2", batch = "rubberwoodGrowth")
    public static void saplingGrowsRubberwoodAndItsTrunkKeepsTheNativeTags(GameTestHelper test) {
        var level = test.getLevel();
        var root = test.absolutePos(ROOT);
        growTree(level, root);
        var state = level.getBlockState(root);
        test.assertTrue(state.is(Rubberwood.LOG.get()) && state.is(BlockTags.LOGS) && state.is(BlockTags.LOGS_THAT_BURN),
                "The sapling must generate its own log with the native log and fuel tags");
        int canopy = 0;
        for (var p : BlockPos.betweenClosed(root.offset(-4, 1, -4), root.offset(4, 12, 4))) {
            if (level.getBlockState(p).is(Rubberwood.LEAVES.get())) {
                canopy++;
            }
        }
        test.assertTrue(canopy >= 16, "The generated canopy must support the configured extraction requirement");
        test.succeed();
    }

    @GameTest(template = "phase2")
    public static void bothVanillaBoatTypesReadBackAndTheSignsUseVanillaBlockEntities(GameTestHelper test) {
        var level = test.getLevel();
        var type = RubberwoodBoatType.TYPE.getValue();
        test.assertTrue(type.getSerializedName().equals("mekenthalpy:rubberwood") && type.getPlanks() == Rubberwood.PLANKS.get(),
                "The boat registry extension must use the rubberwood materials");
        for (var source : List.of(EntityType.BOAT, EntityType.CHEST_BOAT)) {
            var boat = source.create(level);
            boat.setVariant(type);
            var compound = boat.saveWithoutId(new CompoundTag());
            var reloaded = source.create(level);
            reloaded.load(compound);
            test.assertTrue(reloaded.getVariant() == type && reloaded.getDropItem() == (source == EntityType.BOAT
                    ? Rubberwood.BOAT.get() : Rubberwood.CHEST_BOAT.get()), "Boat type and its pickup must survive NBT");
        }
        var pos = test.absolutePos(SITE);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Rubberwood.SIGN.get().defaultBlockState());
        level.setBlockAndUpdate(pos.above(2), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.above(), Rubberwood.HANGING_SIGN.get().defaultBlockState());
        test.assertTrue(level.getBlockEntity(pos).getType() == BlockEntityType.SIGN
                        && BlockEntityType.SIGN.isValid(level.getBlockState(pos))
                        && level.getBlockEntity(pos.above()).getType() == BlockEntityType.HANGING_SIGN
                        && BlockEntityType.HANGING_SIGN.isValid(level.getBlockState(pos.above())),
                "Standing and hanging boards must both use their vanilla text entities");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "latexPipe", timeoutTicks = 750)
    public static void liveRubberwoodSendsFertilizedLatexThroughActualMechanicalPipe(GameTestHelper test) {
        var level = test.getLevel();
        var root = test.absolutePos(ROOT);
        growTree(level, root);
        var pos = root.east();
        level.setBlockAndUpdate(pos, ArborealExtractorBlock.BLOCK.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        var extractor = (ArborealExtractorTile) level.getBlockEntity(pos);
        var destination = pos.east(2);
        level.setBlockAndUpdate(destination, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var target = (TileEntityFluidTank) level.getBlockEntity(destination);
        level.setBlockAndUpdate(pos.east(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pos.east());
        pipe.getTransmitter().setConnectionTypeRaw(Direction.WEST, ConnectionType.PULL);
        pipe.getTransmitter().onModeChange(Direction.WEST);
        pipe.getTransmitter().refreshConnections();
        var fertilizer = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.SOUTH);
        var fluid = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
        test.assertTrue(fertilizer.insertItem(0, new ItemStack(Items.BONE_MEAL), false).isEmpty()
                        && fluid.fill(new FluidStack(Fluids.WATER, 1), FluidAction.EXECUTE) == 0,
                "An actual device port must accept fertilizer and reject fluid input");
        test.runAfterDelay(330, () -> {
            test.assertTrue(target.fluidTank.getFluid().is(EnthalpyFluids.LATEX.get()) && target.fluidTank.getFluidAmount() == 45
                            && extractor.tank().isEmpty() && fertilizer.getStackInSlot(0).isEmpty(),
                    "Expected one boosted cycle of 45 mB delivered to the actual MEK pipe, got "
                            + target.fluidTank.getFluid() + " and " + extractor.tank().getFluid());
            level.removeBlock(root, false);
            test.runAfterDelay(330, () -> {
                test.assertTrue(target.fluidTank.getFluidAmount() == 45 && !level.getBlockState(pos).getValue(BlockStateProperties.LIT),
                        "Cutting the trunk must disable tapping and leave the transported liquid conserved");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "sharedLatex", timeoutTicks = 570)
    public static void shuttingDownOneTapDoesNotDoubleTheWorkAlreadyAccumulated(GameTestHelper test) {
        var level = test.getLevel();
        var root = test.absolutePos(ROOT);
        growTree(level, root);
        var east = root.east();
        var north = root.north();
        var device = ArborealExtractorBlock.BLOCK.get().defaultBlockState();
        level.setBlockAndUpdate(east, device.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        level.setBlockAndUpdate(north, device.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        var active = (ArborealExtractorTile) level.getBlockEntity(east);
        var switched = (ArborealExtractorTile) level.getBlockEntity(north);
        test.runAfterDelay(330, () -> {
            test.assertTrue(active.tank().isEmpty() && switched.tank().isEmpty(),
                    "Two working taps must each accrue only half the single-tree throughput");
            level.setBlockAndUpdate(north.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            test.runAfterDelay(40, () -> {
                test.assertTrue(active.tank().isEmpty() && switched.tank().isEmpty(),
                        "Turning off one tap must not change how much sap was accrued during the shared period");
                test.runAfterDelay(158, () -> {
                    test.assertTrue(active.tank().getFluidAmount() == 30 && switched.tank().isEmpty(),
                            "Only the live tap should finish a single dose after its remaining work");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "oilRefinery", timeoutTicks = 1_320)
    public static void oilSandFlowsThroughMekPipeAndBothFractionsRefineIntoFuel(GameTestHelper test) {
        var level = test.getLevel();
        test.setBlock(SITE, RockMelterBlocks.Variant.MACHINE.block());
        RockMelterTile melter = test.getBlockEntity(SITE);
        var origin = melter.getBlockPos();
        var outward = RelativeSide.RIGHT.getDirection(melter.getDirection());
        var destination = origin.relative(outward, 2);
        level.setBlockAndUpdate(destination, FractionatorBlocks.Variant.MACHINE.block().defaultBlockState());
        var refinery = (FractionatorTile) level.getBlockEntity(destination);
        var inbound = sideOf(refinery.getDirection(), outward.getOpposite());
        refinery.getConfig().getConfig(TransmissionType.FLUID).setDataType(DataType.INPUT, inbound);
        refinery.getConfig().sideChanged(TransmissionType.FLUID, inbound);
        level.setBlockAndUpdate(origin.relative(outward), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        melter.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        melter.getInventorySlots(null).get(1).setStack(new ItemStack(OrganicResources.OIL_SAND.get()));
        melter.energy().setEnergy(9_600);
        refinery.energy().setEnergy(30_000);

        test.runAfterDelay(540, () -> {
            var light = refinery.tank(0, 1).getFluid().copy();
            var heavy = refinery.tank(0, 2).getFluid().copy();
            test.assertTrue(melter.getInventorySlots(null).get(1).isEmpty() && melter.outputTank(0).isEmpty()
                            && refinery.tank(0, 0).isEmpty() && refinery.energy().getEnergy() == 0
                            && light.is(EnthalpyFluids.LIGHT_OIL.get()) && light.getAmount() == 300
                            && heavy.is(EnthalpyFluids.HEAVY_OIL.get()) && heavy.getAmount() == 200,
                    "One oil sand must go through the real pipe and split 500 mB with both physical outputs, got " + light + ", " + heavy);
            refinery.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
            refinery.tank(0, 1).setStack(FluidStack.EMPTY);
            refinery.tank(0, 2).setStack(FluidStack.EMPTY);
            refinery.tank(0, 0).setStack(light);
            refinery.energy().setEnergy(18_000);
            test.runAfterDelay(250, () -> {
                test.assertTrue(refinery.tank(0, 0).isEmpty() && refinery.tank(0, 1).getFluid().is(EnthalpyFluids.REFINED_FUEL.get())
                                && refinery.tank(0, 1).getFluidAmount() == 300 && refinery.tank(0, 2).isEmpty(),
                        "Light oil must make a full-volume single fluid output");
                refinery.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
                refinery.tank(0, 0).setStack(heavy);
                refinery.energy().setEnergy(12_000);
                test.runAfterDelay(173, () -> {
                    test.assertTrue(refinery.tank(0, 0).isEmpty() && refinery.tank(0, 1).getFluidAmount() == 450
                                    && refinery.energy().getEnergy() == 0,
                            "200 mB heavy oil must add exactly 150 mB of the same refined fuel");
                    var generatorPos = destination.south(2);
                    level.setBlockAndUpdate(generatorPos, CombustionDynamoBlocks.Variant.LIQUID.block().defaultBlockState());
                    var generator = (CombustionDynamoTile) level.getBlockEntity(generatorPos);
                    var generatorInlet = RelativeSide.LEFT.getDirection(generator.getDirection());
                    var port = level.getCapability(Capabilities.FluidHandler.BLOCK, generatorPos, generatorInlet);
                    var fuel = refinery.tank(0, 1).extract(450, Action.EXECUTE, AutomationType.INTERNAL);
                    test.assertTrue(port.fill(fuel, FluidAction.EXECUTE) == 450, "The original liquid generator must accept the refined fuel");
                    test.runAfterDelay(313, () -> {
                        test.assertTrue(generator.energy().getEnergy() == 30_000 && generator.fuelTank().getFluidAmount() == 75
                                        && refinery.tank(0, 1).isEmpty(),
                                "Three refined-fuel doses must settle 30000 J and keep the remaining 75 mB");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 120)
    public static void refineryKeepsOneBlockedResidueAndFinishesOnceAfterReadback(GameTestHelper test) {
        var level = test.getLevel();
        var pos = test.absolutePos(SITE);
        var state = FractionatorBlocks.Variant.MACHINE.block().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var tile = (FractionatorTile) level.getBlockEntity(pos);
        tile.tank(0, 0).setStack(new FluidStack(EnthalpyFluids.CREOSOTE.get(), 100));
        tile.energy().setEnergy(600);
        tile.getInventorySlots(null).get(1).setStack(new ItemStack(Items.COBBLESTONE, 64));
        test.runAfterDelay(8, () -> {
            var saved = tile.saveWithoutMetadata(level.registryAccess());
            var work = saved.getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND).getCompound(0);
            test.assertTrue(tile.progress(0) == 0 && tile.energy().getEnergy() == 600 && tile.tank(0, 0).getFluidAmount() == 100
                            && work.isEmpty(),
                    "An obstructed new batch must not spend energy or create an unpaid residue sample");
            tile.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
            tile.energy().setEnergy(15);
            test.runAfterDelay(4, () -> {
                var paid = tile.saveWithoutMetadata(level.registryAccess())
                        .getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND).getCompound(0);
                test.assertTrue(tile.progress(0) == 1 && tile.energy().getEnergy() == 0 && paid.contains("residue"),
                        "The first paid tick must save the known residue");
                tile.getInventorySlots(null).get(1).setStack(new ItemStack(Items.COBBLESTONE, 64));
                tile.energy().setEnergy(585);
                test.runAfterDelay(6, () -> {
                    var stalled = tile.saveWithoutMetadata(level.registryAccess());
                    test.assertTrue(stalled.getList("mekenthalpy_fractionation_lines", Tag.TAG_COMPOUND).getCompound(0).equals(paid)
                                    && tile.energy().getEnergy() == 585,
                            "An obstructed paid batch must preserve its original sampled item and fee");
                    level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                    level.setBlockAndUpdate(pos, state);
                    var restored = (FractionatorTile) level.getBlockEntity(pos);
                    restored.loadWithComponents(stalled, level.registryAccess());
                    restored.getInventorySlots(null).get(1).setStack(ItemStack.EMPTY);
                    test.runAfterDelay(44, () -> {
                        test.assertTrue(restored.energy().getEnergy() == 0 && restored.tank(0, 0).isEmpty()
                                        && restored.tank(0, 1).getFluidAmount() == 40 && restored.tank(0, 2).isEmpty()
                                        && ItemStack.matches(restored.getInventorySlots(null).get(1).getStack(), new ItemStack(Items.GOLD_NUGGET)),
                                "After reopening the slot, exactly the same batch must output one residue and one fluid");
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "oilDeposit")
    public static void theOilFeatureMakesBothMiningVariantsAndOrdinaryLootYieldsBitumen(GameTestHelper test) {
        var world = test.getLevel();
        var at = test.absolutePos(SITE.above(3));
        var feature = world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOptional(ResourceLocation.parse("mekenthalpy:oil_sand")).orElseThrow();
        var generator = world.getChunkSource().getGenerator();
        for (var host : List.of(Blocks.SAND, Blocks.RED_SAND)) {
            var target = host == Blocks.SAND ? OrganicResources.OIL_SAND.get() : OrganicResources.OIL_RED_SAND.get();
            for (var p : BlockPos.betweenClosed(at.offset(-4, -3, -4), at.offset(4, 3, 4))) {
                world.setBlock(p, host.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            for (int x : new int[]{-5, 0, 5}) {
                for (int z : new int[]{-5, 0, 5}) {
                    var chunk = world.getChunkAt(at.offset(x, 0, z));
                    if (!chunk.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)) {
                        Heightmap.primeHeightmaps(chunk, Set.of(Heightmap.Types.OCEAN_FLOOR_WG));
                    }
                }
            }
            var random = RandomSource.create(1915);
            for (int i = 0; i < 12; i++) {
                feature.place(world, generator, random, at);
            }
            var found = BlockPos.findClosestMatch(at, 4, 4, p -> world.getBlockState(p).is(target)).orElseThrow();
            var drops = world.getBlockState(found).getDrops(new LootParams.Builder(world)
                    .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(found))
                    .withParameter(LootContextParams.TOOL, new ItemStack(Items.IRON_SHOVEL)));
            test.assertTrue(drops.stream().anyMatch(stack -> stack.is(item("bitumen"))), "Both colors of oil-bearing sand must drop the same resource");
        }
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 85)
    public static void collectedLatexFormsRubberAndBucketCraftingReturnsTheContainer(GameTestHelper test) {
        var world = test.getLevel();
        test.setBlock(SITE, ColdFormerBlocks.Variant.MACHINE.block());
        ColdFormerTile former = test.getBlockEntity(SITE);
        var goo = new FluidStack(EnthalpyFluids.LATEX.get(), 300);
        former.liquid().setStack(goo);
        former.getInventorySlots(null).getFirst().setStack(new ItemStack(item("forming_mold")));
        former.energy().setEnergy(1_800);
        var bucket = EnthalpyFluids.LATEX.getBucket().asStack();
        var grid = CraftingInput.of(1, 1, List.of(bucket));
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, world).orElseThrow();
        test.assertTrue(ItemStack.matches(recipe.value().assemble(grid, world.registryAccess()), new ItemStack(item("rubber"), 3))
                        && recipe.value().getRemainingItems(grid).getFirst().is(Items.BUCKET),
                "The bucket recipe must turn into three rubber and preserve the empty bucket exactly once");
        test.runAfterDelay(67, () -> {
            test.assertTrue(former.liquid().isEmpty() && former.energy().getEnergy() == 0
                            && former.getInventorySlots(null).stream().anyMatch(slot -> slot.getStack().is(item("rubber"))),
                    "The actual cold former must consume 300 mB and produce one rubber dose");
            test.succeed();
        });
    }

    private static void growTree(ServerLevel level, BlockPos root) {
        for (var p : BlockPos.betweenClosed(root.offset(-3, 0, -3), root.offset(3, 15, 3))) {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlockAndUpdate(root.below(), Blocks.DIRT.defaultBlockState());
        var sapling = Rubberwood.SAPLING.get();
        level.setBlockAndUpdate(root, sapling.defaultBlockState());
        var random = RandomSource.create(67L);
        for (int i = 0; i < 5 && level.getBlockState(root).is(sapling); i++) {
            sapling.advanceTree(level, root, level.getBlockState(root), random);
        }
    }

    private static RelativeSide sideOf(Direction facing, Direction worldDirection) {
        for (var side : RelativeSide.values()) {
            if (side.getDirection(facing) == worldDirection) {
                return side;
            }
        }
        throw new IllegalArgumentException("Invalid horizontal machine side");
    }

    private static net.minecraft.world.item.Item item(String name) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("mekenthalpy:" + name)).orElseThrow();
    }
}
