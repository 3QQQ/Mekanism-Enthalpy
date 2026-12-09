package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.machine.AlchemyDeviceBlocks;
import dev.mekenthalpy.machine.ExperienceCondenserTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.recipe.FluidTransposingRecipe;
import dev.mekenthalpy.recipe.FractionatingRecipe;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class FluidCoverageTest {
    private static final String XP = "mekenthalpy_device_experience";
    private static final String FRACTION = "mekenthalpy_device_experience_hundredths";
    private static final String FRACTIONATOR_LINES = "mekenthalpy_fractionation_lines";

    @GameTest(template = "phase2", batch = "bottlingCatalogue", timeoutTicks = 95)
    public static void allTwentyThreeBottlerRoutesSettleAndTheOldMudBatchRemains(GameTestHelper test) {
        var level = test.getLevel();
        var manager = level.getRecipeManager();
        var recipes = manager.getAllRecipesFor(FluidTransposingRecipe.TYPE.get()).stream().filter(holder -> {
            String path = holder.id().getPath();
            return path.startsWith("fluid_transposing/bottling/") || List.of("fluid_transposing/mud_single",
                    "harvest/bottle_honey", "portable_fluids/bottle_syrup", "portable_fluids/bottle_experience").contains(path);
        }).toList();
        test.assertTrue(recipes.size() == 23, "All original bottling processes must appear in the live recipe manager");
        var field = origin(test, 340);
        var loaded = new ArrayList<FluidTransposerTile>();
        for (int i = 0; i < recipes.size(); i++) {
            var recipe = recipes.get(i).value();
            var tile = transposer(test, grid(field, i));
            var ingredient = recipe.fluidInput().orElseThrow();
            var feed = ingredient.getFluids()[0].copy();
            feed.setAmount(ingredient.amount());
            var material = recipe.input().getItems()[0].copyWithCount(1);
            test.assertTrue(itemPort(test, tile, RelativeSide.LEFT).insertItem(0, material, false).isEmpty()
                            && fluidPort(test, tile, RelativeSide.BACK).fill(feed, FluidAction.EXECUTE) == ingredient.amount(),
                    "The separate native material and fluid ports must accept their recipe inputs for " + recipes.get(i).id());
            tile.energy().setEnergy((long) recipe.ticks() * recipe.energyPerTick());
            loaded.add(tile);
        }
        var old = transposer(test, field.above(9));
        test.assertTrue(itemPort(test, old, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.DIRT, 4), false).isEmpty()
                        && fluidPort(test, old, RelativeSide.BACK).fill(new FluidStack(Fluids.WATER, 1_000), FluidAction.EXECUTE) == 1_000,
                "The original four-item route must still accept automation");
        old.energy().setEnergy(2_400);
        test.runAfterDelay(8, () -> {
            var batch = old.saveWithoutMetadata(level.registryAccess()).getCompound("mekenthalpy_fluid_transposing_work");
            test.assertTrue(batch.getString("recipe").equals("mekenthalpy:fluid_transposing/infuse_mud"),
                    "The original bulk mud process must take priority when it can operate");
            test.runAfterDelay(59, () -> {
                for (int i = 0; i < loaded.size(); i++) {
                    var tile = loaded.get(i);
                    var holder = recipes.get(i);
                    var output = itemPort(test, tile, RelativeSide.FRONT).extractItem(0, 64, false);
                    test.assertTrue(ItemStack.matches(output, holder.value().result()) && tile.energy().getEnergy() == 0
                                    && tile.inputTank().isEmpty() && tile.outputTank().isEmpty() && experience(test, tile) == holder.value().experienceHundredths()
                                    && itemPort(test, tile, RelativeSide.LEFT).getStackInSlot(0).isEmpty(),
                            "The full material, liquid, charge and XP must settle exactly once for " + holder.id());
                    if (holder.id().getPath().endsWith("/water_bottle")) {
                        var potion = output.get(DataComponents.POTION_CONTENTS);
                        test.assertTrue(output.is(Items.POTION) && potion != null && potion.is(Potions.WATER),
                                "Filling plain water must make the vanilla water potion component");
                    }
                }
                test.assertTrue(ItemStack.matches(itemPort(test, old, RelativeSide.FRONT).extractItem(0, 64, false),
                                new ItemStack(Items.MUD, 4)) && old.energy().getEnergy() == 0,
                        "The inherited bulk mud batch must still finish at its previous price");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "refiningCatalogue", timeoutTicks = 120)
    public static void everyRefiningRoutePreservesItsResultAcrossReadback(GameTestHelper test) {
        var level = test.getLevel();
        var keys = List.of("organics/distill_crude_oil", "organics/distill_heavy_oil", "organics/distill_light_oil",
                "organics/distill_resin", "portable_fluids/refine_sap");
        var manager = level.getRecipeManager();
        var origin = origin(test, 352);
        var recipes = new ArrayList<FractionatingRecipe>();
        var loaded = new ArrayList<FractionatorTile>();
        for (int i = 0; i < keys.size(); i++) {
            var recipe = (FractionatingRecipe) manager.byKey(id(keys.get(i))).orElseThrow().value();
            var tile = refinery(test, grid(origin, i));
            var feed = recipe.feed().getFluids()[0].copy();
            feed.setAmount(recipe.feed().amount());
            test.assertTrue(fluidPort(test, tile, RelativeSide.BACK).fill(feed, FluidAction.EXECUTE) == feed.getAmount(),
                    "The original fluid port must accept " + feed);
            tile.energy().setEnergy(10L * recipe.energyPerTick());
            recipes.add(recipe);
            loaded.add(tile);
        }
        test.runAfterDelay(14, () -> {
            var restored = new ArrayList<FractionatorTile>();
            var residue = new ArrayList<ItemStack>();
            for (int i = 0; i < recipes.size(); i++) {
                var old = loaded.get(i);
                var recipe = recipes.get(i);
                var tag = old.saveWithFullMetadata(level.registryAccess());
                var work = tag.getList(FRACTIONATOR_LINES, Tag.TAG_COMPOUND).getCompound(0);
                test.assertTrue(work.getString("recipe").equals(id(keys.get(i)).toString()) && old.progress(0) == 10
                                && old.tank(0, 0).getFluidAmount() == recipe.feed().amount() && old.energy().getEnergy() == 0
                                && experience(test, old) == 0,
                        "The refinery must persist its ten paid ticks without consuming feed or awarding XP early");
                var tile = (FractionatorTile) BlockEntity.loadStatic(old.getBlockPos(), old.getBlockState(), tag, level.registryAccess());
                level.setBlockEntity(tile);
                test.assertTrue(tile.saveWithoutMetadata(level.registryAccess()).getList(FRACTIONATOR_LINES, Tag.TAG_COMPOUND)
                                .getCompound(0).equals(work), "The paid residue sample must remain identical on readback");
                residue.add(ItemStack.parseOptional(level.registryAccess(), work.getCompound("residue")));
                restored.add(tile);
                tile.energy().setEnergy((recipe.ticks() - 10L) * recipe.energyPerTick());
            }
            test.runAfterDelay(75, () -> {
                for (int i = 0; i < recipes.size(); i++) {
                    var tile = restored.get(i);
                    var recipe = recipes.get(i);
                    var light = fluidPort(test, tile, RelativeSide.LEFT).drain(recipe.light().getAmount(), FluidAction.EXECUTE);
                    var heavy = recipe.heavy().isEmpty() ? tile.tank(0, 2).getFluid()
                            : fluidPort(test, tile, RelativeSide.RIGHT).drain(recipe.heavy().getAmount(), FluidAction.EXECUTE);
                    test.assertTrue(FluidStack.matches(light, recipe.light()) && FluidStack.matches(heavy, recipe.heavy())
                                    && ItemStack.matches(itemPort(test, tile, RelativeSide.FRONT).extractItem(0, 64, false), residue.get(i))
                                    && tile.tank(0, 0).isEmpty() && tile.energy().getEnergy() == 0
                                    && experience(test, tile) == recipe.experienceHundredths(),
                            "Fluid, sample, power and exact XP must settle together for " + keys.get(i));
                }
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "fluidProcessExperienceTransfer", timeoutTicks = 480)
    public static void aCondenserCollectsBothMachinesWithoutDuplicatingExperience(GameTestHelper test) {
        var level = test.getLevel();
        var pos = origin(test, 365);
        var transposer = transposer(test, pos.west(2));
        var refinery = refinery(test, pos.east(2));
        test.assertTrue(itemPort(test, transposer, RelativeSide.LEFT).insertItem(0, new ItemStack(Items.STONE_BRICKS, 10), false).isEmpty()
                        && fluidPort(test, transposer, RelativeSide.BACK).fill(new FluidStack(Fluids.WATER, 5_000), FluidAction.EXECUTE) == 5_000
                        && fluidPort(test, refinery, RelativeSide.BACK).fill(new FluidStack(EnthalpyFluids.SAP.get(), 5_000), FluidAction.EXECUTE) == 5_000,
                "Each process must take its own material and working fluid through native ports");
        transposer.energy().setEnergy(20_000);
        refinery.energy().setEnergy(20_000);
        test.runAfterDelay(406, () -> {
            test.assertTrue(transposer.storedExperience() == 1 && refinery.storedExperience() == 1
                            && transposer.energy().getEnergy() == 0 && refinery.energy().getEnergy() == 0
                            && ItemStack.matches(itemPort(test, transposer, RelativeSide.FRONT).extractItem(0, 64, false),
                                    new ItemStack(Items.MOSSY_STONE_BRICKS, 10))
                            && refinery.tank(0, 1).getFluidAmount() == 1_250 && refinery.tank(0, 2).getFluidAmount() == 3_750,
                    "Whole XP must accumulate from ten infusions and five distillations without altering their output or power");
            level.setBlockAndUpdate(pos, AlchemyDeviceBlocks.CONDENSER.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            var condenser = (ExperienceCondenserTile) level.getBlockEntity(pos);
            var tankPos = pos.south(2);
            level.setBlockAndUpdate(tankPos, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
            level.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
            var tank = (TileEntityFluidTank) level.getBlockEntity(tankPos);
            test.runAfterDelay(40, () -> {
                test.assertTrue(transposer.storedExperience() == 0 && refinery.storedExperience() == 0 && condenser.output().isEmpty()
                                && tank.fluidTank.getFluid().is(ExperienceFluid.SOURCE.get()) && tank.fluidTank.getFluidAmount() == 40,
                        "The two complete XP points must arrive exactly once through a real MEK mechanical pipe");
                test.succeed();
            });
        });
    }

    private static FluidTransposerTile transposer(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, FluidTransposerBlocks.Variant.MACHINE.block().defaultBlockState());
        return (FluidTransposerTile) level.getBlockEntity(pos);
    }

    private static FractionatorTile refinery(GameTestHelper test, BlockPos pos) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, FractionatorBlocks.Variant.MACHINE.block().defaultBlockState());
        return (FractionatorTile) level.getBlockEntity(pos);
    }

    private static int experience(GameTestHelper test, TileEntityMekanism machine) {
        var tag = machine.saveWithoutMetadata(test.getLevel().registryAccess());
        return tag.getInt(XP) * 100 + tag.getInt(FRACTION);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", path);
    }

    private static BlockPos grid(BlockPos start, int i) {
        return start.offset(2 * (i % 4), 2 * (i / 16), 2 * ((i / 4) % 4));
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 5, base.getY() + height, chunk.getMinBlockZ() + 5);
    }

    private static IItemHandler itemPort(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Missing configured item port " + side);
        return port;
    }

    private static IFluidHandler fluidPort(GameTestHelper test, TileEntityMekanism tile, RelativeSide side) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(port != null, "Missing configured fluid port " + side);
        return port;
    }
}
