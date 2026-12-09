package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks.Variant;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.FluidDynamoFuelRecipe;
import dev.mekenthalpy.recipe.RockMeltingRecipe;
import mekanism.api.RelativeSide;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.TileEntityEnergyCube;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class CombustionDynamoIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);
    private static final long COAL_ENERGY = 8_000;
    private static final long CHARCOAL_ENERGY = 6_400;
    private static final long LAVA_ENERGY = 8_000;
    private static final long OIL_ENERGY = 8_000;

    @GameTest(template = "phase2", timeoutTicks = 390)
    public static void coalPausesAtCapacityAndTheRestoredDynamoPowersAMekanismCable(GameTestHelper test) {
        var dynamo = placeDynamo(test, MACHINE);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var back = RelativeSide.BACK.getDirection(dynamo.getDirection());
        var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        var exported = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, back);
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:combustion_dynamo")).isPresent()
                        && feed != null && feed.insertItem(0, new ItemStack(Items.LAVA_BUCKET), false).is(Items.LAVA_BUCKET)
                        && feed.insertItem(0, new ItemStack(Items.COAL), false).isEmpty()
                        && exported != null && exported.canExtract() && exported.receiveEnergy(100, true) == 0,
                "The installed machine must accept configured solid fuel and have an output-only power port");
        long capacity = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(capacity - 20);
        test.runAfterDelay(8, () -> {
            test.assertTrue(dynamo.burnRemaining() == 0 && feed.getStackInSlot(0).is(Items.COAL)
                            && dynamo.energy().getEnergy() == capacity - 20,
                    "A full-tick shortfall must not ignite or consume fuel");
            dynamo.energy().setEnergy(capacity - 120);
            test.runAfterDelay(8, () -> {
                test.assertTrue(dynamo.burnRemaining() == 197 && feed.getStackInSlot(0).isEmpty()
                                && dynamo.energy().getEnergy() == capacity,
                        "Three generating ticks must consume one coal and leave 197 credited ticks while stalled");
                var restored = readFromRegion(test, dynamo);
                test.assertTrue(restored.burnRemaining() == 197 && restored.energy().getEnergy() == capacity
                                && restored.getInventorySlots(null).getFirst().isEmpty(),
                        "The region file must restore the credited fuel without bringing back the consumed coal");

                var cube = attachEnergyCube(test, restored);
                test.runAfterDelay(345, () -> {
                    long collected = cube.getEnergyContainer().getEnergy();
                    test.assertTrue(restored.burnRemaining() == 0 && restored.energy().getEnergy() == 0
                                    && collected == capacity - 120 + COAL_ENERGY,
                            "Expected 39880 J in the cube. Cube=" + collected + ", buffer=" + restored.energy().getEnergy()
                                    + ", remaining=" + restored.burnRemaining() + ", port=" + back + ", eject="
                                    + restored.getConfig().getConfig(TransmissionType.ENERGY).isEjecting());
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 650)
    public static void lavaFromNativeMechanicalPipeSettlesExactlyAndPausesWhenFull(GameTestHelper test) {
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.LAVA.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var left = RelativeSide.LEFT.getDirection(dynamo.getDirection());
        var recipes = level.getRecipeManager();
        var melt = (RockMeltingRecipe) recipes.byKey(ResourceLocation.parse("mekenthalpy:rock_melting/netherrack"))
                .orElseThrow().value();
        var fuel = (FluidDynamoFuelRecipe) recipes.byKey(ResourceLocation.parse("mekenthalpy:fluid_dynamo_fuel/lava"))
                .orElseThrow().value();
        test.assertTrue(recipes.byKey(ResourceLocation.parse("mekenthalpy:lava_dynamo")).isPresent()
                        && (long) melt.output().getAmount() * fuel.energyPerTick() * fuel.burnTicks() < melt.minimumEnergy() * fuel.input().amount(),
                "Default lava payback must stay below the rock melter's minimum batch energy");
        var input = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, left);
        test.assertTrue(input != null && input.getTanks() == 1
                        && input.fill(new FluidStack(Fluids.WATER, 125), FluidAction.EXECUTE) == 0,
                "The lava dynamo must expose one recipe-filtered fluid inlet");
        var melterPos = pos.relative(left, 2);
        level.setBlockAndUpdate(melterPos, RockMelterBlocks.BLOCK.get().defaultBlockState());
        var melter = (RockMelterTile) level.getBlockEntity(melterPos);
        melter.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        level.setBlockAndUpdate(pos.relative(left), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var rockFeed = level.getCapability(Capabilities.ItemHandler.BLOCK, melterPos,
                RelativeSide.LEFT.getDirection(melter.getDirection()));
        test.assertTrue(rockFeed != null && rockFeed.insertItem(0, new ItemStack(Items.NETHERRACK, 2), false).isEmpty(),
                "The native rock melter item port must receive both netherrack");
        melter.energy().setEnergy(60_000);
        long capacity = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(capacity - 79);
        test.runAfterDelay(155, () -> {
            test.assertTrue(rockFeed.getStackInSlot(0).isEmpty() && melter.energy().getEnergy() == 0
                            && melter.outputTank(0).isEmpty()
                            && dynamo.fuelTank().getFluidAmount() == 250 && dynamo.burnRemaining() == 0
                            && input.drain(125, FluidAction.EXECUTE).isEmpty() && dynamo.energy().getEnergy() == capacity - 79,
                    "Two real rock melting batches must deliver 250 mB into a fill-only inlet before the dynamo can ignite");
            dynamo.energy().setEnergy(capacity - 80);
            test.runAfterDelay(20, () -> {
                test.assertTrue(dynamo.fuelTank().getFluidAmount() == 125 && dynamo.burnRemaining() == 99
                                && dynamo.energy().getEnergy() == capacity,
                        "A full buffer must hold 99 owed ticks and leave the other 125 mB untouched");
                var restored = readFromRegion(test, dynamo);
                test.assertTrue(restored.fuelTank().getFluidAmount() == 125 && restored.burnRemaining() == 99
                                && restored.energy().getEnergy() == capacity,
                        "Region files must retain the unburnt lava and paid combustion separately");
                var cube = attachEnergyCube(test, restored);
                test.runAfterDelay(415, () -> {
                    test.assertTrue(restored.fuelTank().isEmpty() && restored.energy().getEnergy() == 0 && restored.burnRemaining() == 0
                                    && cube.getEnergyContainer().getEnergy() == capacity - 80 + 2 * LAVA_ENERGY,
                            "The native cable and cube must collect the original buffer and exactly 16000 J from 250 mB of lava");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 375)
    public static void foodDynamoReturnsAContainerOnceAndWaitsForItsOutput(GameTestHelper test) {
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.FOOD.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var direction = dynamo.getDirection();
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(direction));
        var cups = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(direction));
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:food_dynamo")).isPresent()
                        && input != null && cups != null && input.insertItem(0, new ItemStack(Items.COAL), false).is(Items.COAL)
                        && input.insertItem(0, new ItemStack(Items.MUSHROOM_STEW), false).isEmpty(),
                "The food dynamo must have a native, recipe-filtered feed and a separate container return");
        dynamo.getInventorySlots(null).get(2).setStack(new ItemStack(Items.BOWL, 64));
        long capacity = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(capacity - 40);
        test.runAfterDelay(10, () -> {
            test.assertTrue(input.getStackInSlot(0).is(Items.MUSHROOM_STEW) && cups.getStackInSlot(0).getCount() == 64
                            && dynamo.energy().getEnergy() == capacity - 40 && dynamo.burnRemaining() == 0,
                    "A blocked container return must prevent food consumption and ignition");
            test.assertTrue(cups.extractItem(0, 1, false).is(Items.BOWL), "The native output must free space for a bowl");
            test.runAfterDelay(10, () -> {
                test.assertTrue(input.getStackInSlot(0).isEmpty() && cups.getStackInSlot(0).getCount() == 64
                                && dynamo.energy().getEnergy() == capacity && dynamo.burnRemaining() == 99,
                        "One generating tick must consume one stew, return one bowl and hold 99 paid ticks");
                var restored = readFromRegion(test, dynamo);
                test.assertTrue(restored.getInventorySlots(null).getFirst().isEmpty()
                                && restored.getInventorySlots(null).get(2).getCount() == 64 && restored.burnRemaining() == 99,
                        "The region file must retain the finished bowl return and prepaid burn independently");
                var cube = attachEnergyCube(test, restored);
                test.runAfterDelay(310, () -> {
                    test.assertTrue(cube.getEnergyContainer().getEnergy() == capacity - 40 + 4_000
                                    && restored.energy().getEnergy() == 0 && restored.burnRemaining() == 0
                                    && restored.getInventorySlots(null).get(2).getCount() == 64,
                            "The MEK cable must settle exactly 4000 J and completing the burn must not return another bowl");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 270)
    public static void gemDynamoUsesMekanismFluoriteAndVanillaAmethystWithoutAcceptingOtherFuels(GameTestHelper test) {
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.GEM.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var input = level.getCapability(Capabilities.ItemHandler.BLOCK, dynamo.getBlockPos(),
                RelativeSide.LEFT.getDirection(dynamo.getDirection()));
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:gem_dynamo")).isPresent()
                        && input != null && input.insertItem(0, new ItemStack(Items.BREAD), false).is(Items.BREAD)
                        && input.insertItem(0, new ItemStack(Items.COAL), false).is(Items.COAL)
                        && input.insertItem(0, MekanismItems.FLUORITE_GEM.asStack(), false).isEmpty(),
                "The native gem feed must use its own recipes and accept Mekanism fluorite via the common tag");
        var cube = attachEnergyCube(test, dynamo);
        test.runAfterDelay(86, () -> {
            test.assertTrue(input.getStackInSlot(0).isEmpty() && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == 0
                            && cube.getEnergyContainer().getEnergy() == 6_000,
                    "The wired cube must receive exactly 6000 J from one fluorite gem");
            test.assertTrue(input.insertItem(0, new ItemStack(Items.AMETHYST_SHARD), false).isEmpty(),
                    "The same machine must accept the default amethyst recipe after finishing fluorite");
            test.runAfterDelay(132, () -> {
                test.assertTrue(input.getStackInSlot(0).isEmpty() && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == 0
                                && cube.getEnergyContainer().getEnergy() == 15_600,
                        "The second consumed gem must contribute its own exact 9600 J");
                test.succeed();
            });
        });
    }

    static CombustionDynamoTile readFromRegion(GameTestHelper test, CombustionDynamoTile dynamo) {
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        level.getChunkSource().save(true);
        var chunk = level.getChunkSource().chunkMap.read(new ChunkPos(pos)).join().orElseThrow();
        var saved = chunk.getList("block_entities", Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast)
                .filter(tag -> tag.getInt("x") == pos.getX() && tag.getInt("y") == pos.getY() && tag.getInt("z") == pos.getZ())
                .findFirst().orElseThrow();
        var restored = (CombustionDynamoTile) BlockEntity.loadStatic(pos, dynamo.getBlockState(), saved, level.registryAccess());
        restored.setLevel(level);
        level.setBlockEntity(restored);
        return restored;
    }

    @GameTest(template = "phase2", timeoutTicks = 555)
    public static void biomassOilPowersTheLiquidDynamoThroughNativePipesAndCable(GameTestHelper test) {
        test.setBlock(MACHINE, CombustionDynamoBlocks.Variant.LIQUID.block());
        CombustionDynamoTile dynamo = test.getBlockEntity(MACHINE);
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var left = RelativeSide.LEFT.getDirection(dynamo.getDirection());
        var right = left.getOpposite();
        var input = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, left);
        var lavaPos = pos.relative(right, 2);
        level.setBlockAndUpdate(lavaPos, CombustionDynamoBlocks.Variant.LAVA.block().defaultBlockState());
        var lavaDynamo = (CombustionDynamoTile) level.getBlockEntity(lavaPos);
        var lavaInput = level.getCapability(Capabilities.FluidHandler.BLOCK, lavaPos,
                RelativeSide.LEFT.getDirection(lavaDynamo.getDirection()));
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:liquid_fuel_dynamo")).isPresent()
                        && input != null && lavaInput != null && input.fill(new FluidStack(Fluids.LAVA, 250), FluidAction.EXECUTE) == 0
                        && lavaInput.fill(EnthalpyFluids.BIOMASS_OIL.asStack(250), FluidAction.EXECUTE) == 0
                        && input.fill(EnthalpyFluids.BIOMASS_OIL.asStack(250), FluidAction.SIMULATE) == 250 && dynamo.fuelTank().isEmpty(),
                "Native capabilities must enforce machine-specific recipes and simulate without changing the tank");

        var pyroPos = pos.relative(left, 2);
        level.setBlockAndUpdate(pyroPos, Attribute.setFacing(Variant.PYROLYZER.block().defaultBlockState(), left));
        var pyro = (SolidProcessorTile) level.getBlockEntity(pyroPos);
        pyro.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
        level.setBlockAndUpdate(pos.relative(left), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, pyroPos,
                RelativeSide.LEFT.getDirection(pyro.getDirection()));
        test.assertTrue(feed != null && feed.insertItem(0, MekanismItems.BIO_FUEL.asStack(4), false).isEmpty(),
                "The pyrolyzer must accept all four pieces of bio fuel at the native item input");
        pyro.energy().setEnergy(6_400);
        long capacity = dynamo.energy().getMaxEnergy();
        dynamo.energy().setEnergy(capacity);
        test.runAfterDelay(110, () -> {
            var collected = dynamo.fuelTank().getFluid();
            test.assertTrue(feed.getStackInSlot(0).isEmpty() && pyro.energy().getEnergy() == 0 && pyro.liquid().isEmpty()
                            && ItemStack.matches(pyro.getInventorySlots(null).get(1).getStack(), new ItemStack(Items.CHARCOAL))
                            && collected.is(EnthalpyFluids.BIOMASS_OIL.get()) && collected.getAmount() == 250
                            && dynamo.energy().getEnergy() == capacity && dynamo.burnRemaining() == 0,
                    "The pyrolyzer must settle exactly one oil batch, which the full generator must keep entirely unburnt");
            var cube = attachEnergyCube(test, dynamo);
            test.runAfterDelay(345, () -> {
                test.assertTrue(dynamo.fuelTank().isEmpty() && dynamo.energy().getEnergy() == 0 && dynamo.burnRemaining() == 0
                                && cube.getEnergyContainer().getEnergy() == capacity + OIL_ENERGY && lavaDynamo.fuelTank().isEmpty(),
                        "The liquid dynamo must consume 250 mB exactly once and export 8000 J beyond the initial buffer");
                test.succeed();
            });
        });
    }

    static TileEntityEnergyCube attachEnergyCube(GameTestHelper test, CombustionDynamoTile dynamo) {
        var level = test.getLevel();
        var pos = dynamo.getBlockPos();
        var back = RelativeSide.BACK.getDirection(dynamo.getDirection());
        var cubePos = pos.relative(back, 2);
        level.setBlockAndUpdate(cubePos, MekanismBlocks.BASIC_ENERGY_CUBE.get().defaultBlockState());
        var cube = (TileEntityEnergyCube) level.getBlockEntity(cubePos);
        var config = cube.getConfig().getConfig(TransmissionType.ENERGY);
        for (var side : RelativeSide.values()) {
            config.setDataType(DataType.INPUT, side);
        }
        level.setBlockAndUpdate(pos.relative(back), MekanismBlocks.BASIC_UNIVERSAL_CABLE.get().defaultBlockState());
        return cube;
    }

    @GameTest(template = "phase2", timeoutTicks = 280)
    public static void wetKelpRunsThePyrolysisAndCharcoalPowerLoopWithNoExtraEnergy(GameTestHelper test) {
        var pyroPos = new BlockPos(2, 1, 0);
        test.setBlock(pyroPos, Variant.PYROLYZER.block());
        SolidProcessorTile pyro = test.getBlockEntity(pyroPos);
        var dynamo = placeDynamo(test, MACHINE);
        pyro.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.KELP, 8));
        pyro.energy().setEnergy(6_400);
        test.runAfterDelay(84, () -> {
            var level = test.getLevel();
            var output = level.getCapability(Capabilities.ItemHandler.BLOCK, pyro.getBlockPos(),
                    RelativeSide.FRONT.getDirection(pyro.getDirection()));
            var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, dynamo.getBlockPos(),
                    RelativeSide.LEFT.getDirection(dynamo.getDirection()));
            test.assertTrue(output != null && feed != null, "The two machines must expose native sided item transfer");
            ItemStack charcoal = output.extractItem(0, 1, false);
            test.assertTrue(charcoal.is(Items.CHARCOAL) && feed.insertItem(0, charcoal, false).isEmpty()
                            && pyro.energy().getEnergy() == 0 && pyro.liquid().getFluidAmount() == 250,
                    "One paid batch of wet biomass must yield the fuel being tested");
            test.runAfterDelay(165, () -> {
                test.assertTrue(dynamo.energy().getEnergy() == CHARCOAL_ENERGY && dynamo.burnRemaining() == 0
                                && feed.getStackInSlot(0).isEmpty() && output.getStackInSlot(0).isEmpty(),
                        "Default pyrolysis charcoal must return at most its production energy and consume the fuel once");
                test.succeed();
            });
        });
    }

    private static CombustionDynamoTile placeDynamo(GameTestHelper test, BlockPos pos) {
        test.setBlock(pos, CombustionDynamoBlocks.BLOCK.get());
        return test.getBlockEntity(pos);
    }
}
