package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.FlowRegulatorBlocks;
import dev.mekenthalpy.machine.FlowRegulatorTile;
import dev.mekenthalpy.menu.UtilityDeviceMenu;
import dev.mekenthalpy.recipe.ColdFormingRecipe;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpyforgeboundqa")
@PrefixGameTestTemplate(false)
public final class ForgeboundAlloyTransportTest {
    private static final int ALLOW_FLUID = 1 << (UtilityDeviceMenu.FLUID_MODE - UtilityDeviceMenu.ITEM_MODE);
    private static final String CORE = "forgebound";
    private static final String ARCANA = "forgebound_arcana";

    @GameTest(template = "phase2", batch = "forgeboundAlloyTransport", timeoutTicks = 1_900)
    public static void realForgeboundSmelteriesFeedFilteredMekPipesAndSettleAllTheirAlloys(GameTestHelper test) {
        var level = test.getLevel();
        boolean core = ModList.get().isLoaded(CORE);
        boolean arcana = ModList.get().isLoaded(ARCANA);
        test.assertTrue(level.getRecipeManager().byKey(cast(CORE, "obsidian")).isPresent() == core
                        && level.getRecipeManager().byKey(cast(ARCANA, "astral_gold_ingot")).isPresent() == arcana,
                "The obsidian and Arcana casting recipes must follow their actual mod registries independently");
        if (!core) {
            test.succeed();
            return;
        }

        var plans = new ArrayList<>(List.of(
                new Plan("bronze_ingot", CORE, molten("bronze", 576), item(CORE, "bronze_ingot", 4), 144,
                        List.of(), 0),
                new Plan("aluminum_brass_ingot", CORE, molten("aluminum_brass", 576), item(CORE, "aluminum_brass_ingot", 4), 144,
                        List.of(molten("aluminum", 440), molten("copper", 144)), 8),
                new Plan("alumite_ingot", CORE, molten("alumite", 144), item(CORE, "alumite_ingot", 1), 144,
                        List.of(molten("aluminum", 264), molten("iron", 96), molten("obsidian", 96)), 24),
                new Plan("manyullyn_ingot", CORE, molten("manyullyn", 144), item(CORE, "manyullyn_ingot", 1), 144,
                        List.of(molten("ardite", 160), molten("cobalt", 144)), 16),
                new Plan("pig_iron_ingot", CORE, molten("pig_iron", 144), item(CORE, "pig_iron_ingot", 1), 144,
                        List.of(molten("iron", 144), molten("emerald", 640), molten("blood", 80)), 0),
                new Plan("obsidian", CORE, molten("obsidian", 288), new ItemStack(Items.OBSIDIAN), 288,
                        List.of(new FluidStack(Fluids.WATER, 1_000), new FluidStack(Fluids.LAVA, 1_000)), 0)));
        if (arcana) {
            plans.add(new Plan("astral_gold_ingot", ARCANA, fluid(ARCANA, "molten_astral_gold", 144), item(ARCANA, "astral_gold_ingot", 1),
                    144, List.of(molten("gold", 144), molten("emerald", 160)), 0));
        }

        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        var origin = new BlockPos(chunk.getMinBlockX() + 3, base.getY() + 235, chunk.getMinBlockZ() + 4);
        var circuits = new ArrayList<Circuit>();
        for (int i = 0; i < plans.size(); i++) {
            circuits.add(install(test, origin.above(i * 5), plans.get(i)));
        }

        test.runAfterDelay(12, () -> {
            for (var circuit : circuits) {
                var drain = drain(test, circuit);
                test.assertTrue(drain.getTankCapacity(0) == 5_760, "The actual 2×2 Forgebound smeltery must form before transfers");
                feed(test, drain, new FluidStack(Fluids.WATER, 17));
                if (circuit.plan().charges().isEmpty()) {
                    startSolidBronze(test, circuit);
                } else {
                    for (var input : circuit.plan().charges().subList(0, circuit.plan().charges().size() - 1)) {
                        feed(test, drain, input);
                    }
                }
            }

            test.runAfterDelay(20, () -> {
                for (var circuit : circuits) {
                    var plan = circuit.plan();
                    var drain = drain(test, circuit);
                    int initial = plan.charges().stream().limit(Math.max(0, plan.charges().size() - 1)).mapToInt(FluidStack::getAmount).sum();
                    test.assertTrue(total(drain) == initial + 17 && circuit.servo().tank().isEmpty()
                                    && circuit.former().liquid().isEmpty() && circuit.former().energy().getEnergy() == circuit.castingCost(),
                            "The selective extraction must retain precursors and prevent an unpaid or premature cast: " + plan.path());
                    if (plan.charges().isEmpty()) {
                        continue;
                    }
                    if (plan.path().equals("manyullyn_ingot")) {
                        level.setBlockAndUpdate(circuit.chamber().offset(2, 0, 1), Blocks.AIR.defaultBlockState());
                        test.assertTrue(drain.getTankCapacity(0) == 0 && drain.drain(144, FluidAction.EXECUTE).isEmpty(),
                                "An unformed smeltery must stop extraction without consuming precursors");
                        level.setBlockAndUpdate(circuit.chamber().offset(2, 0, 1), block(CORE, "seared_bricks").defaultBlockState());
                        test.assertTrue(total(drain) == initial + 17, "Reforming must recover both the retained precursor and the decoy layer");
                    }
                    var finalCharge = plan.charges().getLast();
                    if (plan.path().equals("obsidian")) {
                        fillFromMekTank(test, circuit, finalCharge);
                    } else {
                        feed(test, drain, finalCharge);
                    }
                }
                test.succeedWhen(() -> {
                    for (var circuit : circuits) {
                        verifySettlement(test, circuit);
                    }
                    LogUtils.getLogger().info("MKE_FORGEBOUND_ALLOY_QA: {} formed smelteries conserved precursor layers, cast output and Mekanism pipe buffers", circuits.size());
                });
            });
        });
    }

    private static Circuit install(GameTestHelper test, BlockPos chamber, Plan plan) {
        var level = test.getLevel();
        var brick = block(CORE, "seared_bricks").defaultBlockState();
        for (int offset = 0; offset < 2; offset++) {
            level.setBlockAndUpdate(chamber.offset(0, -1, offset), brick);
            level.setBlockAndUpdate(chamber.offset(1, -1, offset), brick);
            level.setBlockAndUpdate(chamber.offset(-1, 0, offset), brick);
        }
        level.setBlockAndUpdate(chamber.south(2), brick);
        level.setBlockAndUpdate(chamber.offset(2, 0, 1), brick);
        var controller = chamber.north();
        var fuel = controller.east();
        var outlet = chamber.east(2);
        var inlet = chamber.offset(1, 0, 2);
        place(level, controller, block(CORE, "smeltery_controller"), Direction.NORTH);
        place(level, fuel, block(CORE, "seared_tank"), Direction.NORTH);
        place(level, outlet, block(CORE, "smeltery_drain"), Direction.EAST);
        place(level, inlet, block(CORE, "smeltery_drain"), Direction.SOUTH);

        var servoPos = outlet.east();
        var pipePos = servoPos.east();
        var formerPos = pipePos.east();
        place(level, servoPos, FlowRegulatorBlocks.Variant.TURBO.block(), Direction.EAST);
        var servo = (FlowRegulatorTile) level.getBlockEntity(servoPos);
        servo.setFilterFluid(0, plan.product().copyWithAmount(1));
        servo.toggleFilterMode(ALLOW_FLUID);
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        place(level, formerPos, ColdFormerBlocks.Variant.BASIC.block(), Direction.EAST);
        var former = (ColdFormerTile) level.getBlockEntity(formerPos);
        if (!plan.path().equals("obsidian")) {
            var moldPort = itemPort(test, formerPos, RelativeSide.LEFT.getDirection(Direction.EAST));
            test.assertTrue(moldPort.insertItem(0, item(CORE, "ingot_cast", 1), false).isEmpty(), "Use the original Forgebound mold in the factory");
        }
        var recipe = (ColdFormingRecipe) level.getRecipeManager().byKey(cast(plan.namespace(), plan.path())).orElseThrow().value();
        test.assertTrue(recipe.liquid().amount() == plan.volume() && plan.product().getAmount() == plan.result().getCount() * plan.volume(),
                "Factory batch sizes must match the actual Forgebound alloy and casting quantities");
        long castingCost = (long) recipe.energyPerTick() * recipe.ticks() * plan.result().getCount();
        former.energy().setEnergy(castingCost);
        return new Circuit(chamber, controller, fuel, outlet, inlet, servo, (TileEntityMechanicalPipe) level.getBlockEntity(pipePos),
                former, plan, castingCost);
    }

    private static void startSolidBronze(GameTestHelper test, Circuit circuit) {
        var fuel = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, circuit.fuel(), Direction.UP);
        test.assertTrue(fuel != null, "The smeltery's original fuel tank must provide the fluid capability");
        feed(test, fuel, new FluidStack(Fluids.LAVA, 300));
        var inputs = itemPort(test, circuit.controller(), Direction.NORTH);
        for (int slot = 0; slot < 3; slot++) {
            test.assertTrue(inputs.insertItem(slot, new ItemStack(Items.COPPER_INGOT), false).isEmpty(), "Load real copper ingots");
        }
        test.assertTrue(inputs.insertItem(3, item(CORE, "tin_ingot", 1), false).isEmpty(), "Load one real Forgebound tin ingot");
    }

    private static void fillFromMekTank(GameTestHelper test, Circuit circuit, FluidStack fluid) {
        var level = test.getLevel();
        var source = circuit.inlet().south(2);
        level.setBlockAndUpdate(source, MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var tank = (TileEntityFluidTank) level.getBlockEntity(source);
        tank.fluidTank.setStack(fluid);
        var pipePos = circuit.inlet().south();
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
        pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
    }

    private static void verifySettlement(GameTestHelper test, Circuit circuit) {
        var plan = circuit.plan();
        var former = circuit.former();
        var outputs = itemPort(test, former.getBlockPos(), Direction.EAST);
        int items = 0;
        for (int slot = 0; slot < outputs.getSlots(); slot++) {
            var stack = outputs.getStackInSlot(slot);
            test.assertTrue(stack.isEmpty() || stack.is(plan.result().getItem()), "The original output type must be preserved: " + plan.path());
            items += stack.getCount();
        }
        var drain = drain(test, circuit);
        test.assertTrue(items == plan.result().getCount() && former.energy().getEnergy() == 0 && former.liquid().isEmpty()
                        && circuit.servo().tank().isEmpty() && circuit.pipe().getTransmitter().getBufferWithFallback().isEmpty()
                        && drain.drain(plan.product(), FluidAction.SIMULATE).isEmpty() && total(drain) == plan.remainder() + 17
                        && drain.drain(new FluidStack(Fluids.WATER, 17), FluidAction.SIMULATE).getAmount() == 17,
                "All paid product, unchanged decoy layer, residual precursor, and intermediates must reconcile: " + plan.path());
        if (!plan.path().equals("obsidian")) {
            var retainedMold = former.getInventorySlots(null).getFirst().getStack();
            test.assertTrue(retainedMold.is(item(CORE, "ingot_cast", 1).getItem()), "The original reusable mold must remain installed");
        } else {
            var level = test.getLevel();
            var feeder = (TileEntityFluidTank) level.getBlockEntity(circuit.inlet().south(2));
            var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(circuit.inlet().south());
            test.assertTrue(feeder.fluidTank.isEmpty() && pipe.getTransmitter().getBufferWithFallback().isEmpty(),
                    "The MEK-to-Forgebound lava leg must deliver its entire bucket");
        }
        if (plan.charges().isEmpty()) {
            var inventory = itemPort(test, circuit.controller(), Direction.NORTH);
            for (int slot = 0; slot < inventory.getSlots(); slot++) {
                test.assertTrue(inventory.getStackInSlot(slot).isEmpty(), "Each bronze input must be billed at the original smeltery");
            }
            var fuel = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, circuit.fuel(), Direction.UP);
            test.assertTrue(fuel.getFluidInTank(0).getAmount() == 15, "The complete solid melt must spend exactly nineteen 15 mB fuel doses");
        }
    }

    private static ResourceLocation cast(String namespace, String path) {
        return id("mekenthalpy", "integration/" + namespace + "/cold_forming/" + path);
    }

    private static void place(ServerLevel level, BlockPos pos, Block block, Direction direction) {
        level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
    }

    private static IItemHandler itemPort(GameTestHelper test, BlockPos pos, Direction side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        test.assertTrue(port != null, "Expected the actual item capability at " + pos);
        return port;
    }

    private static IFluidHandler drain(GameTestHelper test, Circuit circuit) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, circuit.outlet(), Direction.EAST);
        test.assertTrue(port != null, "Expected the actual Forgebound drain capability");
        return port;
    }

    private static void feed(GameTestHelper test, IFluidHandler target, FluidStack fluid) {
        test.assertTrue(target.fill(fluid, FluidAction.EXECUTE) == fluid.getAmount(), "Feed one exact fluid charge: " + fluid);
    }

    private static int total(IFluidHandler tank) {
        int amount = 0;
        for (int slot = 0; slot < tank.getTanks(); slot++) {
            amount += tank.getFluidInTank(slot).getAmount();
        }
        return amount;
    }

    private static Block block(String namespace, String path) {
        return BuiltInRegistries.BLOCK.getOptional(id(namespace, path)).orElseThrow();
    }

    private static ItemStack item(String namespace, String path, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id(namespace, path)).orElseThrow(), count);
    }

    private static FluidStack molten(String metal, int amount) {
        return fluid(CORE, "molten_" + metal, amount);
    }

    private static FluidStack fluid(String namespace, String path, int amount) {
        return new FluidStack(BuiltInRegistries.FLUID.getOptional(id(namespace, path)).orElseThrow(), amount);
    }

    private static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    private record Plan(String path, String namespace, FluidStack product, ItemStack result, int volume, List<FluidStack> charges, int remainder) {
    }

    private record Circuit(BlockPos chamber, BlockPos controller, BlockPos fuel, BlockPos outlet, BlockPos inlet, FlowRegulatorTile servo,
                           TileEntityMechanicalPipe pipe, ColdFormerTile former, Plan plan, long castingCost) {
    }
}
