package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.ColdFormingRecipe;
import dev.mekenthalpy.recipe.SolidProcessingRecipe;
import dev.mekenthalpy.recipe.SolidProcessingRecipe.Kind;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.machine.TileEntityCrusher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class ColdCoverageTest {
    @GameTest(template = "phase2", batch = "coldFormingCatalogue", timeoutTicks = 275)
    public static void allSevenColdRoutesFinishWithExactAmountAndEnergy(GameTestHelper test) {
        var level = test.getLevel();
        var cases = List.of(
                new Cast("water_ice", Fluids.WATER, 1_000, 2_000, Items.ICE, 1, false),
                new Cast("water_snowball", Fluids.WATER, 500, 1_000, Items.SNOWBALL, 4, true),
                new Cast("lava", Fluids.LAVA, 1_000, 8_000, Items.OBSIDIAN, 1, false),
                new Cast("honey", EnthalpyFluids.HONEY.get(), 1_000, 2_000, Items.HONEY_BLOCK, 1, false),
                new Cast("ender", EnthalpyFluids.ENDER.get(), 250, 20_000, Items.ENDER_PEARL, 1, true),
                new Cast("redstone", EnthalpyFluids.REDSTONE.get(), 900, 72_000, Items.REDSTONE_BLOCK, 1, false),
                new Cast("glowstone", EnthalpyFluids.GLOWSTONE.get(), 1_000, 80_000, Items.GLOWSTONE, 1, false));
        var origin = origin(test, 333);
        var tiles = new ArrayList<ColdFormerTile>();
        for (int i = 0; i < cases.size(); i++) {
            var plan = cases.get(i);
            var tile = former(test, grid(origin, i), ColdFormerBlocks.Variant.MACHINE);
            var rule = (ColdFormingRecipe) level.getRecipeManager().byKey(id("cold_forming/catalog/" + plan.name())).orElseThrow().value();
            test.assertTrue(rule.liquid().amount() == plan.amount() && (long) rule.ticks() * rule.energyPerTick() == plan.energy(),
                    "Stored recipe amounts must match the catalogue for " + plan.name());
            var moldPort = items(test, tile, RelativeSide.LEFT);
            if (plan.ball() || plan.fluid() != Fluids.WATER) {
                test.assertTrue(moldPort.insertItem(0, EnthalpyItems.BALL_CAST.toStack(), false).isEmpty(), "The reusable cast must fit");
            }
            test.assertTrue(fluids(test, tile, RelativeSide.BACK).fill(new FluidStack(plan.fluid(), plan.amount()), FluidAction.EXECUTE) == plan.amount(),
                    "The rear line must accept " + plan.name());
            tile.energy().setEnergy(Math.min(tile.energy().getMaxEnergy(), plan.energy()));
            tiles.add(tile);
        }
        test.runAfterDelay(5, () -> {
            for (int i = 0; i < cases.size(); i++) {
                var plan = cases.get(i);
                var tile = tiles.get(i);
                if (!plan.ball() && plan.fluid() != Fluids.WATER) {
                    test.assertTrue(tile.progressTicks(0) == 0 && tile.energy().getEnergy() == Math.min(tile.energy().getMaxEnergy(), plan.energy()),
                            "An unrelated ball cast must not start an empty-mold recipe");
                    tile.getInventorySlots(null).getFirst().setEmpty();
                }
            }
            test.runAfterDelay(108, () -> {
                topUpHighEnergy(test, cases, tiles, 1);
                test.runAfterDelay(86, () -> {
                    topUpHighEnergy(test, cases, tiles, 2);
                    test.runAfterDelay(46, () -> {
                        for (int i = 0; i < cases.size(); i++) {
                            var plan = cases.get(i);
                            var tile = tiles.get(i);
                            var mold = tile.getInventorySlots(null).getFirst().getStack();
                            test.assertTrue(ItemStack.matches(items(test, tile, RelativeSide.FRONT).extractItem(0, 64, false),
                                            new ItemStack(plan.result(), plan.count()))
                                            && tile.liquid().isEmpty() && tile.energy().getEnergy() == 0
                                            && (plan.ball() ? mold.is(EnthalpyItems.BALL_CAST.get()) : mold.isEmpty()),
                                    "The batch must settle its full output and volume, preserving the optional cast for " + plan.name());
                        }
                        test.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "crystallizingCatalogue", timeoutTicks = 320)
    public static void nineCrystalRoutesConsumeSeedsAndWaterAndSulfurReturnsToMekDust(GameTestHelper test) {
        var cases = List.of(
                new Crystal("amethyst", Items.AMETHYST_CLUSTER, 2_000, 20_000),
                new Crystal("apatite", item("mekenthalpy:apatite"), 500, 5_000),
                new Crystal("cinnabar", item("mekenthalpy:cinnabar"), 500, 5_000),
                new Crystal("diamond", Items.DIAMOND, 2_000, 20_000),
                new Crystal("emerald", Items.EMERALD, 2_000, 20_000),
                new Crystal("lapis", Items.LAPIS_LAZULI, 2_000, 20_000),
                new Crystal("niter", item("mekenthalpy:niter"), 500, 5_000),
                new Crystal("quartz", Items.QUARTZ, 2_000, 20_000),
                new Crystal("sulfur", item("mekenthalpy:sulfur_crystal"), 500, 5_000));
        var level = test.getLevel();
        var pos = origin(test, 346);
        var tiles = new ArrayList<SolidProcessorTile>();
        for (int i = 0; i < cases.size(); i++) {
            var plan = cases.get(i);
            var at = grid(pos, i);
            level.setBlockAndUpdate(at, SolidProcessorBlocks.Variant.CRYSTALLIZER.block().defaultBlockState());
            var tile = (SolidProcessorTile) level.getBlockEntity(at);
            var rule = (SolidProcessingRecipe) level.getRecipeManager().byKey(id("crystallizing/catalog/" + plan.name())).orElseThrow().value();
            test.assertTrue(rule.kind() == Kind.CRYSTALLIZING && rule.fluidInput().orElseThrow().amount() == plan.amount()
                            && (long) rule.ticks() * rule.energyPerTick() == plan.energy() && rule.primary().is(plan.item()),
                    "The actual catalogue must retain the original water and energy for " + plan.name());
            var seed = rule.input().getItems()[0].copy();
            test.assertTrue(items(test, tile, RelativeSide.LEFT).insertItem(0, seed, false).isEmpty()
                            && fluids(test, tile, RelativeSide.BACK).fill(new FluidStack(Fluids.WATER, plan.amount()), FluidAction.EXECUTE)
                                    == plan.amount(),
                    "All nine seeds and water doses must enter through normal MEK ports");
            tile.energy().setEnergy(plan.energy());
            tiles.add(tile);
        }
        test.runAfterDelay(106, () -> {
            ItemStack sulfur = ItemStack.EMPTY;
            for (int i = 0; i < cases.size(); i++) {
                var plan = cases.get(i);
                var tile = tiles.get(i);
                var product = items(test, tile, RelativeSide.FRONT).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(product, new ItemStack(plan.item())) && tile.liquid().isEmpty()
                                && tile.energy().getEnergy() == 0 && items(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                        "Water, power and one seed must match the exact crystallized output for " + plan.name());
                if (plan.name().equals("sulfur")) {
                    sulfur = product;
                }
            }
            var crusherPos = pos.south(7);
            level.setBlockAndUpdate(crusherPos, MekanismBlocks.CRUSHER.get().defaultBlockState());
            var crusher = (TileEntityCrusher) level.getBlockEntity(crusherPos);
            crusher.getInventorySlots(null).getFirst().setStack(sulfur);
            crusher.getEnergyContainer().setEnergy(crusher.getTicksRequired() * crusher.getEnergyContainer().getEnergyPerTick());
            test.runAfterDelay(crusher.getTicksRequired() + 7, () -> {
                test.assertTrue(crusher.getInventorySlots(null).getFirst().isEmpty()
                                && ItemStack.matches(crusher.getInventorySlots(null).get(1).getStack(), new ItemStack(item("mekanism:dust_sulfur")))
                                && crusher.getEnergyContainer().getEnergy() == 0,
                        "One crystallized sulfur must return exactly one native Mekanism dust");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "coldFormingLiveMekNetworks", timeoutTicks = 390)
    public static void aSingleColdFormerFaithfullyPaysEightyThousandAcrossNativeNetworks(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 359);
        var tile = former(test, pos, ColdFormerBlocks.Variant.MACHINE);
        var source = pos.south(2);
        level.setBlockAndUpdate(source, RockMelterBlocks.Variant.MACHINE.block().defaultBlockState());
        var melter = (RockMelterTile) level.getBlockEntity(source);
        var fluidConfig = melter.getConfig().getConfig(TransmissionType.FLUID);
        var fluidSide = RelativeSide.fromDirections(melter.getDirection(), Direction.NORTH);
        fluidConfig.setDataType(DataType.OUTPUT, fluidSide);
        melter.getConfig().sideChanged(TransmissionType.FLUID, fluidSide);
        fluidConfig.setEjecting(true);
        melter.outputTank(0).setStack(new FluidStack(EnthalpyFluids.GLOWSTONE.get(), 1_000));
        level.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());

        var cubePos = pos.above(2);
        level.setBlockAndUpdate(cubePos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) level.getBlockEntity(cubePos);
        var output = RelativeSide.fromDirections(cube.getDirection(), Direction.DOWN);
        var conf = cube.getConfig().getConfig(TransmissionType.ENERGY);
        conf.setDataType(DataType.OUTPUT, output);
        cube.getConfig().sideChanged(TransmissionType.ENERGY, output);
        conf.setEjecting(true);
        cube.getEnergyContainer().setEnergy(80_000);
        level.setBlockAndUpdate(pos.above(), MekanismBlocks.BASIC_UNIVERSAL_CABLE.get().defaultBlockState());
        test.runAfterDelay(285, () -> {
            test.assertTrue(ItemStack.matches(items(test, tile, RelativeSide.FRONT).extractItem(0, 64, false), new ItemStack(Items.GLOWSTONE))
                            && tile.liquid().isEmpty() && melter.outputTank(0).isEmpty()
                            && tile.energy().getEnergy() == 0 && cube.getEnergyContainer().getEnergy() == 0,
                    "A real pipe and cable must deliver exactly one fluid lot and 80,000 J to a smaller native buffer");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "ballCastNativeUpgrades", timeoutTicks = 75)
    public static void allFourInstallersCarryTheBallCastAndItsPaidWaterBatch(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 370);
        var start = former(test, pos, ColdFormerBlocks.Variant.MACHINE);
        test.assertTrue(items(test, start, RelativeSide.LEFT).insertItem(0, EnthalpyItems.BALL_CAST.toStack(), false).isEmpty()
                        && fluids(test, start, RelativeSide.BACK).fill(new FluidStack(Fluids.WATER, 500), FluidAction.EXECUTE) == 500,
                "The native ports must start a snowball batch");
        start.energy().setEnergy(150);
        var variant = List.of(ColdFormerBlocks.Variant.BASIC, ColdFormerBlocks.Variant.ADVANCED,
                ColdFormerBlocks.Variant.ELITE, ColdFormerBlocks.Variant.ULTIMATE);
        var installer = List.of(MekanismItems.BASIC_TIER_INSTALLER.asStack(), MekanismItems.ADVANCED_TIER_INSTALLER.asStack(),
                MekanismItems.ELITE_TIER_INSTALLER.asStack(), MekanismItems.ULTIMATE_TIER_INSTALLER.asStack());
        test.runAfterDelay(10, () -> {
            var player = InnovationEquipmentTest.player(test);
            var tile = start;
            try {
                player.setPos(Vec3.atBottomCenterOf(pos.south()));
                var block = new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false);
                for (int i = 0; i < installer.size(); i++) {
                    var stack = installer.get(i);
                    player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                    test.assertTrue(stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, block)).consumesAction()
                                    && level.getBlockState(pos).is(variant.get(i).block()),
                            "The Mekanism installer must produce the expected tier");
                    tile = (ColdFormerTile) level.getBlockEntity(pos);
                    test.assertTrue(tile.progressTicks(0) == 6 && tile.energy().getEnergy() == 0 && tile.liquid().getFluidAmount() == 500
                                    && tile.getInventorySlots(null).getFirst().getStack().is(EnthalpyItems.BALL_CAST.get()),
                            "The new tier must recover original cast, water, and six already-paid ticks");
                }
            } finally {
                level.getServer().getPlayerList().remove(player);
            }
            var ultimate = tile;
            ultimate.energy().setEnergy(850);
            test.runAfterDelay(41, () -> {
                test.assertTrue(ItemStack.matches(items(test, ultimate, RelativeSide.FRONT).extractItem(0, 64, false),
                                        new ItemStack(Items.SNOWBALL, 4))
                                && ultimate.liquid().isEmpty() && ultimate.energy().getEnergy() == 0
                                && ultimate.getInventorySlots(null).getFirst().getStack().is(EnthalpyItems.BALL_CAST.get()),
                        "The ultimate tier must pay only the last 34 ticks and preserve the reusable cast");
                test.succeed();
            });
        });
    }

    private static void topUpHighEnergy(GameTestHelper test, List<Cast> cases, List<ColdFormerTile> tiles, int stage) {
        for (int i = 0; i < cases.size(); i++) {
            var tile = tiles.get(i);
            long capacity = tile.energy().getMaxEnergy();
            long left = cases.get(i).energy() - stage * capacity;
            test.assertTrue(tile.energy().getEnergy() == 0, "An exact first charge must have settled");
            if (left > 0) {
                tile.energy().setEnergy(Math.min(left, capacity));
            }
        }
    }

    private static ColdFormerTile former(GameTestHelper test, BlockPos pos, ColdFormerBlocks.Variant variant) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, variant.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        return (ColdFormerTile) level.getBlockEntity(pos);
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(name)).orElseThrow();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", path);
    }

    private static BlockPos grid(BlockPos start, int i) {
        return start.offset(2 * (i % 4), 0, 2 * (i / 4));
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 4, base.getY() + height, chunk.getMinBlockZ() + 5);
    }

    private static IItemHandler items(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var cap = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(cap != null, "Expected native item port " + side);
        return cap;
    }

    private static IFluidHandler fluids(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var cap = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(cap != null, "Expected native fluid port " + side);
        return cap;
    }

    private record Cast(String name, Fluid fluid, int amount, int energy, Item result, int count, boolean ball) {
    }

    private record Crystal(String name, Item item, int amount, int energy) {
    }
}
