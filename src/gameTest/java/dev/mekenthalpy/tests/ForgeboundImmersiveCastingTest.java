package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import mekanism.common.tile.TileEntityFluidTank;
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
public final class ForgeboundImmersiveCastingTest {
    private static final String CROSS = "mekenthalpy:integration/forgebound_immersiveengineering/";
    private static final String ROD_MOLD = "immersiveengineering:mold_rod";

    @GameTest(template = "phase2", batch = "productivemetalworksImmersiveCasting", timeoutTicks = 82)
    public static void theActualNinetyMillibucketSteelProviderCastsTwoImmersiveRods(GameTestHelper test) {
        var level = test.getLevel();
        boolean enabled = ModList.get().isLoaded("immersiveengineering") && ModList.get().isLoaded("productivemetalworks");
        var key = id("mekenthalpy:integration/productivemetalworks_immersiveengineering/cold_forming/steel_rod");
        test.assertTrue(level.getRecipeManager().byKey(key).isPresent() == enabled, "Load the measured casting recipe only with its real providers");
        if (!enabled) {
            test.succeed();
            return;
        }
        var pos = origin(test, 220);
        var steel = BuiltInRegistries.FLUID.getOptional(id("productivemetalworks:molten_steel")).orElseThrow();
        level.setBlockAndUpdate(pos.south(2), MekanismBlocks.BASIC_FLUID_TANK.get().defaultBlockState());
        var source = (TileEntityFluidTank) level.getBlockEntity(pos.south(2));
        source.fluidTank.setStack(new FluidStack(steel, 90));
        level.setBlockAndUpdate(pos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var former = (ColdFormerTile) level.getBlockEntity(pos);
        var moldPort = itemPort(test, pos, RelativeSide.LEFT.getDirection(Direction.NORTH));
        test.assertTrue(moldPort.insertItem(0, stack(ROD_MOLD, 1), false).isEmpty(), "Use the actual Immersive Engineering mold");
        former.energy().setEnergy(1_500);
        level.setBlockAndUpdate(pos.south(), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pos.south());
        pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
        test.runAfterDelay(72, () -> {
            test.assertTrue(ItemStack.matches(itemPort(test, pos, Direction.NORTH).getStackInSlot(0), stack("immersiveengineering:stick_steel", 2))
                            && source.fluidTank.isEmpty() && pipe.getTransmitter().getBufferWithFallback().isEmpty()
                            && former.liquid().isEmpty() && former.energy().getEnergy() == 0
                            && ItemStack.matches(moldPort.getStackInSlot(0), stack(ROD_MOLD, 1)),
                    "MEK pipe and cold former must conserve the 90 mB ingot-equivalent while casting two real rods");
            LogUtils.getLogger().info("MKE_PRODUCTIVE_STEEL_QA: real Productive Metalworks liquid cast two Immersive Engineering rods");
            test.succeed();
        });
    }

    @GameTest(template = "phase2", batch = "forgeboundImmersiveCasting", timeoutTicks = 1_900)
    public static void castAndRemeltBothImmersiveRodsWithoutLosingMetal(GameTestHelper test) {
        var level = test.getLevel();
        boolean enabled = ModList.get().isLoaded("forgebound") && ModList.get().isLoaded("immersiveengineering");
        for (String recipe : List.of("cold_forming/aluminum_ingot", "cold_forming/aluminum_rod", "cold_forming/iron_rod",
                "remelting/aluminum_rod", "remelting/iron_rod")) {
            test.assertTrue(level.getRecipeManager().byKey(id(CROSS + recipe)).isPresent() == enabled,
                    "The foreign output and serializer must require both providers: " + recipe);
        }
        if (!enabled) {
            test.succeed();
            return;
        }

        var origin = origin(test, 207);
        var egress = new ArrayList<Pour>();
        egress.add(install(test, origin, "aluminum", "forgebound:ingot_cast", "forgebound:aluminum_ingot", 1, 1_250));
        egress.add(install(test, origin.east(3), "aluminum", "mekenthalpy:forming_mold", "immersiveengineering:ingot_aluminum", 1, 1_250));
        egress.add(install(test, origin.east(6), "aluminum", ROD_MOLD, "immersiveengineering:stick_aluminum", 2, 1_500));
        egress.add(install(test, origin.east(9), "iron", ROD_MOLD, "immersiveengineering:stick_iron", 2, 1_500));
        test.runAfterDelay(93, () -> {
            var returns = new ArrayList<Remelt>();
            for (var pour : egress) {
                var factory = pour.former();
                var product = itemPort(test, factory.getBlockPos(), Direction.NORTH).extractItem(0, 64, false);
                test.assertTrue(ItemStack.matches(product, pour.expected()) && factory.energy().getEnergy() == 0
                                && factory.liquid().isEmpty() && pour.source().getFluidInTank(0).isEmpty()
                                && pour.pipe().getTransmitter().getBufferWithFallback().isEmpty()
                                && ItemStack.matches(pour.mold().getStackInSlot(0), pour.tool()),
                        "Use the correct reusable mold and consume exactly one ingot-equivalent through the real MEK pipe: " + pour.expected());
                if (product.getCount() == 2) {
                    returns.add(loadMelter(test, factory.getBlockPos().north(3), product, pour.feed()));
                }
            }
            test.succeedWhen(() -> {
                for (var remelt : returns) {
                    var output = remelt.product();
                    var expected = remelt.expected();
                    test.assertTrue(FluidStack.matches(output.getFluidInTank(0), expected)
                                    && FluidStack.matches(output.drain(expected, FluidAction.SIMULATE), expected)
                                    && remelt.input().getStackInSlot(0).isEmpty() && remelt.input().getStackInSlot(1).isEmpty(),
                            "Two real IE rods must remelt to one 144 mB ingot-equivalent of the same metal");
                    int expectedFuel = expected.is(BuiltInRegistries.FLUID.getOptional(id("forgebound:molten_iron")).orElseThrow()) ? 60 : 210;
                    test.assertTrue(remelt.fuel().getFluidInTank(0).getAmount() == expectedFuel,
                            "The Forgebound melter must use its original heat and fuel accounting");
                }
                LogUtils.getLogger().info("MKE_FORGEBOUND_IE_QA: distinct aluminum ingot molds and two 144 mB rod round trips through real equipment");
            });
        });
    }

    @GameTest(template = "phase2", batch = "forgeboundImmersiveCasting", timeoutTicks = 70)
    public static void theImmersiveRodMoldPressesSteelFromAllInstalledProviders(GameTestHelper test) {
        var level = test.getLevel();
        boolean enabled = ModList.get().isLoaded("immersiveengineering");
        String recipe = "mekenthalpy:integration/immersiveengineering/press/rod/steel";
        test.assertTrue(level.getRecipeManager().byKey(id(recipe)).isPresent() == enabled, "The steel pressing route must follow IE availability");
        if (!enabled) {
            test.succeed();
            return;
        }
        var charges = new ArrayList<>(List.of("mekanism:ingot_steel", "immersiveengineering:ingot_steel"));
        if (ModList.get().isLoaded("forgebound_metallurgy")) {
            charges.add("forgebound_metallurgy:steel_ingot");
        }
        var origin = origin(test, 214);
        var machines = new ArrayList<SolidProcessorTile>();
        for (int i = 0; i < charges.size(); i++) {
            var pos = origin.east(3 * i);
            level.setBlockAndUpdate(pos, SolidProcessorBlocks.Variant.PRESS.block().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            var tile = (SolidProcessorTile) level.getBlockEntity(pos);
            test.assertTrue(itemPort(test, pos, RelativeSide.LEFT.getDirection(Direction.NORTH)).insertItem(0, stack(charges.get(i), 1), false).isEmpty()
                            && itemPort(test, pos, RelativeSide.RIGHT.getDirection(Direction.NORTH)).insertItem(0, stack(ROD_MOLD, 1), false).isEmpty(),
                    "Load one actual steel ingot and the original rod mold: " + charges.get(i));
            tile.energy().setEnergy(1_600);
            machines.add(tile);
        }
        test.runAfterDelay(48, () -> {
            for (var tile : machines) {
                var pos = tile.getBlockPos();
                test.assertTrue(ItemStack.matches(itemPort(test, pos, Direction.NORTH).getStackInSlot(0), stack("immersiveengineering:stick_steel", 2))
                                && ItemStack.matches(itemPort(test, pos, RelativeSide.RIGHT.getDirection(Direction.NORTH)).getStackInSlot(0), stack(ROD_MOLD, 1))
                                && itemPort(test, pos, RelativeSide.LEFT.getDirection(Direction.NORTH)).getStackInSlot(0).isEmpty()
                                && tile.energy().getEnergy() == 0,
                        "Pressing must consume one steel ingot and exactly 1,600 J while retaining its tool");
            }
            LogUtils.getLogger().info("MKE_FORGEBOUND_IE_QA: steel rods pressed with the actual IE tool and {} steel providers", machines.size());
            test.succeed();
        });
    }

    private static Pour install(GameTestHelper test, BlockPos pos, String metal, String mold, String result, int count, long fee) {
        var level = test.getLevel();
        var tankPos = pos.south(2);
        var pipePos = pos.south();
        var feed = new FluidStack(BuiltInRegistries.FLUID.getOptional(id("forgebound:molten_" + metal)).orElseThrow(), 144);
        level.setBlockAndUpdate(pos, ColdFormerBlocks.Variant.MACHINE.block().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        var former = (ColdFormerTile) level.getBlockEntity(pos);
        var tool = stack(mold, 1);
        var moldPort = itemPort(test, pos, RelativeSide.LEFT.getDirection(Direction.NORTH));
        test.assertTrue(moldPort.insertItem(0, tool, false).isEmpty(), "The original tool must fit the selected recipe");
        former.energy().setEnergy(fee);
        place(test, tankPos, "forgebound:seared_tank");
        var source = fluidPort(test, tankPos, Direction.NORTH);
        test.assertTrue(source.fill(feed, FluidAction.EXECUTE) == 144, "Use one measured ingot-equivalent from a real Forgebound tank");
        level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(pipePos);
        pipe.getTransmitter().setConnectionTypeRaw(Direction.SOUTH, ConnectionType.PULL);
        return new Pour(former, source, pipe, moldPort, tool, stack(result, count), feed);
    }

    private static Remelt loadMelter(GameTestHelper test, BlockPos pos, ItemStack rods, FluidStack expected) {
        place(test, pos.below(), "forgebound:seared_tank");
        place(test, pos, "forgebound:seared_melter");
        var fuel = fluidPort(test, pos.below(), Direction.UP);
        test.assertTrue(fuel.fill(new FluidStack(Fluids.LAVA, 375), FluidAction.EXECUTE) == 375, "Fuel the actual melter with its original lava");
        var inventory = itemPort(test, pos, Direction.NORTH);
        test.assertTrue(inventory.insertItem(0, rods.copyWithCount(1), false).isEmpty()
                        && inventory.insertItem(1, rods.copyWithCount(1), false).isEmpty(),
                "The actual Forgebound melting inventory must accept the two newly cast rods");
        return new Remelt(inventory, fuel, fluidPort(test, pos, Direction.NORTH), expected);
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var base = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(base);
        return new BlockPos(chunk.getMinBlockX() + 2, base.getY() + height, chunk.getMinBlockZ() + 6);
    }

    private static void place(GameTestHelper test, BlockPos pos, String block) {
        test.getLevel().setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.getOptional(id(block)).orElseThrow().defaultBlockState());
    }

    private static IItemHandler itemPort(GameTestHelper test, BlockPos pos, Direction side) {
        var port = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
        test.assertTrue(port != null, "Expected the actual item capability at " + pos);
        return port;
    }

    private static IFluidHandler fluidPort(GameTestHelper test, BlockPos pos, Direction side) {
        var port = test.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
        test.assertTrue(port != null, "Expected the actual fluid capability at " + pos);
        return port;
    }

    private static ItemStack stack(String item, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id(item)).orElseThrow(), count);
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }

    private record Pour(ColdFormerTile former, IFluidHandler source, TileEntityMechanicalPipe pipe, IItemHandler mold,
                        ItemStack tool, ItemStack expected, FluidStack feed) {
    }

    private record Remelt(IItemHandler input, IFluidHandler fuel, IFluidHandler product, FluidStack expected) {
    }
}
