package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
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
public final class ProductiveMetalworksCastingTest {
    private static final String PROVIDER = "productivemetalworks";
    private static final String SCRAP = "minecraft:netherite_scrap";
    private static final long ENERGY = 1_250;
    private static final List<Casting> CASTINGS = List.of(
            new Casting("constantan", "mekenthalpy:constantan_ingot"),
            new Casting("electrum", "mekenthalpy:electrum_ingot"),
            new Casting("invar", "mekenthalpy:invar_ingot"),
            new Casting("lead", "mekanism:ingot_lead"),
            new Casting("netherite_scrap", SCRAP),
            new Casting("netherite", "minecraft:netherite_ingot"),
            new Casting("nickel", "mekenthalpy:nickel_ingot"),
            new Casting("silver", "mekenthalpy:silver_ingot"),
            new Casting("steel", "mekanism:ingot_steel"));

    @GameTest(template = "phase2", batch = "productiveMetalworksCasting", timeoutTicks = 900)
    public static void nativeFoundriesRemeltAndRecastNineMetalsThroughMekanism(GameTestHelper test) {
        var level = test.getLevel();
        boolean enabled = ModList.get().isLoaded(PROVIDER);
        for (var casting : CASTINGS) {
            var key = ResourceLocation.parse("mekenthalpy:integration/productivemetalworks/cold_forming/" + casting.recipe());
            test.assertTrue(level.getRecipeManager().byKey(key).isPresent() == enabled,
                    "Casting must follow the real metal provider: " + casting.recipe());
        }
        if (!enabled) {
            test.succeed();
            return;
        }

        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        var center = new BlockPos(chunk.getMinBlockX() + 7, base.getY() + 38, chunk.getMinBlockZ() + 8);
        var lines = new ArrayList<Line>();
        var mold = new ItemStack(BuiltInRegistries.ITEM.getOptional(providerId("ingot_cast")).orElseThrow());
        for (int i = 0; i < CASTINGS.size(); i++) {
            var casting = CASTINGS.get(i);
            lines.add(install(test, center.above(6 * i), casting, mold));
        }

        test.startSequence()
                .thenWaitUntil(() -> {
                    for (var line : lines) {
                        test.assertTrue(level.getBlockState(line.controller()).getValue(BlockStateProperties.ATTACHED)
                                        && level.getCapability(Capabilities.FluidHandler.BLOCK, line.drain(), Direction.NORTH) != null,
                                "The real foundry and its drain must form: " + line.expected());
                    }
                })
                .thenExecute(() -> {
                    for (var line : lines) {
                        var input = itemPort(test, line.controller(), Direction.NORTH);
                        test.assertTrue(input.insertItem(0, line.expected().copy(), false).isEmpty(),
                                "The native foundry must accept its charge: " + line.expected());
                    }
                })
                .thenWaitUntil(() -> {
                    for (var line : lines) {
                        test.assertTrue(ItemStack.matches(line.output().getStackInSlot(0), line.expected()),
                                "Recast the real foundry's output through the MEK pipe: " + line.expected()
                                        + ", liquid=" + line.former().liquid().getFluid()
                                        + ", output=" + line.output().getStackInSlot(0)
                                        + ", energy=" + line.former().energy().getEnergy()
                                        + ", progress=" + line.former().progressTicks(0));
                    }
                })
                .thenExecute(() -> {
                    for (var line : lines) {
                        var drain = fluidPort(test, line.drain());
                        test.assertTrue(drain.drain(Integer.MAX_VALUE, FluidAction.SIMULATE).isEmpty()
                                        && line.pipe().getTransmitter().getBufferWithFallback().isEmpty()
                                        && line.former().liquid().isEmpty() && line.former().energy().getEnergy() == 0
                                        && ItemStack.matches(line.mold().getStackInSlot(0), mold)
                                        && itemPort(test, line.controller(), Direction.NORTH).getStackInSlot(0).isEmpty()
                                        && fluidPort(test, line.fuel()).getFluidInTank(0).getAmount() < 1_000,
                                "The round trip must consume one item and 1250 J with no leftover liquid or used-up mold: " + line.expected());
                    }
                })
                .thenExecute(() -> {
                    var scrap = lines.get(4);
                    scrap.output().extractItem(0, 1, false);
                    scrap.former().energy().setEnergy(ENERGY);
                    var debris = BuiltInRegistries.FLUID.getOptional(providerId("molten_ancient_debris")).orElseThrow();
                    test.assertTrue(fluidPort(test, scrap.drain()).fill(new FluidStack(debris, 99), FluidAction.EXECUTE) == 99,
                            "Supply one millibucket less than the native scrap recipe through the drain");
                })
                .thenIdle(55)
                .thenExecute(() -> {
                    var scrap = lines.get(4);
                    test.assertTrue(scrap.output().getStackInSlot(0).isEmpty() && scrap.former().liquid().getFluidAmount() == 99
                                    && scrap.former().energy().getEnergy() == ENERGY,
                            "A 99 mB load must remain whole and free of processing charges");
                    var debris = BuiltInRegistries.FLUID.getOptional(providerId("molten_ancient_debris")).orElseThrow();
                    test.assertTrue(fluidPort(test, scrap.drain()).fill(new FluidStack(debris, 1), FluidAction.EXECUTE) == 1,
                            "Send the last millibucket through the same drain");
                })
                .thenWaitUntil(() -> {
                    var scrap = lines.get(4);
                    test.assertTrue(ItemStack.matches(scrap.output().getStackInSlot(0), scrap.expected())
                                    && scrap.former().energy().getEnergy() == 0 && scrap.former().liquid().isEmpty()
                                    && ItemStack.matches(scrap.mold().getStackInSlot(0), mold),
                            "Exactly 100 mB and 1250 J must produce one scrap and retain the reusable cast");
                })
                .thenExecute(() -> LogUtils.getLogger().info(
                        "MKE_METALWORKS_CASTING_QA: nine native foundry round trips; 99 mB waited untouched and 100 mB cast one scrap"))
                .thenSucceed();
    }

    private static Line install(GameTestHelper test, BlockPos center, Casting casting, ItemStack mold) {
        var level = test.getLevel();
        var controller = center.north(2);
        var fuel = controller.west();
        var drain = controller.east();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                var pos = center.offset(x, 0, z);
                boolean wall = Math.abs(x) == 2 || Math.abs(z) == 2;
                place(test, pos.below(), wall ? "black_fire_bricks" : "liquid_heating_coil");
                if (wall) {
                    place(test, pos, "black_fire_bricks");
                }
            }
        }
        place(test, fuel, "black_foundry_tank");
        place(test, drain, "black_foundry_drain");
        test.assertTrue(fluidPort(test, fuel).fill(new FluidStack(Fluids.LAVA, 1_000), FluidAction.EXECUTE) == 1_000,
                "Prime the native foundry's reservoir with lava");
        var controllerState = BuiltInRegistries.BLOCK.getOptional(providerId("black_foundry_controller")).orElseThrow().defaultBlockState();
        level.setBlockAndUpdate(controller, controllerState.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));

        var formerPos = drain.north(2);
        level.setBlockAndUpdate(formerPos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var former = (ColdFormerTile) level.getBlockEntity(formerPos);
        var moldPort = itemPort(test, formerPos, RelativeSide.LEFT.getDirection(Direction.NORTH));
        test.assertTrue(moldPort.insertItem(0, mold.copy(), false).isEmpty(), "Use the actual Productive Metalworks ingot cast");
        former.energy().setEnergy(ENERGY);
        var pipePos = drain.north();
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
        pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
        var expected = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(casting.item())).orElseThrow());
        return new Line(controller, fuel, drain, pipe, former, moldPort, itemPort(test, formerPos, Direction.NORTH), expected);
    }

    private static void place(GameTestHelper test, BlockPos pos, String block) {
        test.getLevel().setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getOptional(providerId(block)).orElseThrow().defaultBlockState());
    }

    private static IItemHandler itemPort(GameTestHelper test, BlockPos pos, Direction side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        test.assertTrue(port != null, "Expected an item capability at " + pos);
        return port;
    }

    private static IFluidHandler fluidPort(GameTestHelper test, BlockPos pos) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.NORTH);
        test.assertTrue(port != null, "Expected a fluid capability at " + pos);
        return port;
    }

    private static ResourceLocation providerId(String path) {
        return ResourceLocation.fromNamespaceAndPath(PROVIDER, path);
    }

    private record Casting(String recipe, String item) {
    }

    private record Line(BlockPos controller, BlockPos fuel, BlockPos drain, TileEntityMechanicalPipe pipe, ColdFormerTile former,
                        IItemHandler mold, IItemHandler output, ItemStack expected) {
    }
}
