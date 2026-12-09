package dev.mekenthalpy.tests;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.OrganicInfuserBlocks;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.transmitter.TileEntityMechanicalPipe;
import mekanism.common.tile.transmitter.TileEntityUniversalCable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mekenthalpycreateqa")
@PrefixGameTestTemplate(false)
public final class ImmersiveFluidIntegrationTest {
    @GameTest(template = "immersive_fuel_banks", batch = "immersiveFluidIntegration", timeoutTicks = 980)
    public static void realFuelBucketsPauseAtFullChargeThenDeliverExactPower(GameTestHelper test) {
        var level = test.getLevel();
        var specs = List.of(
                new Fuel("biodiesel", "immersiveengineering", 68_000),
                new Fuel("diesel", "immersivepetroleum", 43_500),
                new Fuel("gasoline", "immersivepetroleum", 13_500));
        var installed = new ArrayList<Fuel>();
        for (var fuel : specs) {
            boolean enabled = ModList.get().isLoaded("immersiveengineering") && ModList.get().isLoaded(fuel.namespace());
            test.assertTrue(level.getRecipeManager().byKey(id("fuel/" + fuel.name())).isPresent() == enabled,
                    "Every optional fuel must follow the appropriate mod condition");
            if (enabled) {
                installed.add(fuel);
            }
        }
        if (installed.isEmpty()) {
            test.succeed();
            return;
        }
        var banks = new ArrayList<FuelBank>();
        for (int i = 0; i < installed.size(); i++) {
            var spec = installed.get(i);
            var pos = test.absolutePos(new BlockPos(2 + 4 * i, 1, 1));
            level.setBlockAndUpdate(pos, CombustionDynamoBlocks.Variant.LIQUID.block().defaultBlockState()
                    .setValue(BlockStateProperties.FACING, Direction.NORTH));
            var dynamo = (CombustionDynamoTile) level.getBlockEntity(pos);
            var left = RelativeSide.LEFT.getDirection(dynamo.getDirection());
            var sourcePos = pos.relative(left, 2);
            level.setBlockAndUpdate(sourcePos, BufferBlocks.Variant.FLUIDS.block().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, left.getOpposite()));
            var reservoir = (BufferTile) level.getBlockEntity(sourcePos);
            var bucket = stack(spec.namespace() + ":" + spec.name() + "_bucket", 1);
            var fillSide = RelativeSide.LEFT.getDirection(reservoir.getDirection());
            var input = level.getCapability(Capabilities.FluidHandler.BLOCK, sourcePos, fillSide);
            test.assertTrue(input != null, "The actual reservoir must expose its normal fill capability");
            var emptied = FluidUtil.tryEmptyContainer(bucket, input, 1_000, null, true);
            var nativeFluid = BuiltInRegistries.FLUID.getOptional(ResourceLocation.fromNamespaceAndPath(
                    spec.namespace(), spec.name())).orElseThrow();
            test.assertTrue(emptied.isSuccess() && emptied.getResult().is(Items.BUCKET)
                            && FluidStack.matches(reservoir.tank(0).getFluid(), new FluidStack(nativeFluid, 1_000)),
                    "A genuine provider bucket must supply exactly 1,000 mB and leave a single empty bucket");
            var config = reservoir.getConfig().getConfig(TransmissionType.FLUID);
            config.setDataType(DataType.OUTPUT_1, RelativeSide.FRONT);
            reservoir.getConfig().sideChanged(TransmissionType.FLUID, RelativeSide.FRONT);
            config.setEjecting(true);
            var pipePos = pos.relative(left);
            level.setBlockAndUpdate(pipePos, MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
            long capacity = dynamo.energy().getMaxEnergy();
            dynamo.energy().setEnergy(capacity);
            banks.add(new FuelBank(spec, reservoir, dynamo, pipePos, capacity));
        }

        var cubes = new ArrayList<TileEntityEnergyCube>();
        test.runAfterDelay(55, () -> {
            for (var bank : banks) {
                var dynamo = bank.dynamo();
                test.assertTrue(bank.reservoir().tank(0).isEmpty() && dynamo.fuelTank().getFluidAmount() == 1_000
                                && dynamo.burnRemaining() == 0 && dynamo.energy().getEnergy() == bank.initialEnergy(),
                        "The full generator must receive the whole dose through a real pipe and avoid igniting");
                cubes.add(CombustionDynamoIntegrationTest.attachEnergyCube(test, dynamo));
            }
        });
        test.runAfterDelay(787, () -> test.succeedWhen(() -> {
            for (int i = 0; i < banks.size(); i++) {
                var bank = banks.get(i);
                var pipe = (TileEntityMechanicalPipe) level.getBlockEntity(bank.pipePos());
                var dynamo = bank.dynamo();
                var output = RelativeSide.BACK.getDirection(dynamo.getDirection());
                var cable = (TileEntityUniversalCable) level.getBlockEntity(dynamo.getBlockPos().relative(output));
                long inCable = cable.getTransmitter().getBufferWithFallback();
                long collected = cubes.get(i).getEnergyContainer().getEnergy();
                long expected = bank.initialEnergy() + bank.fuel().joules();
                long stored = dynamo.energy().getEnergy();
                int unburnt = dynamo.fuelTank().getFluidAmount();
                int remaining = dynamo.burnRemaining();
                int inPipe = pipe.getTransmitter().getBufferWithFallback().getAmount();
                test.assertTrue(collected == expected && stored == 0 && inCable == 0 && unburnt == 0 && remaining == 0 && inPipe == 0,
                        bank.fuel().name() + " expected " + expected + " J and collected " + collected
                                + " J, with " + stored + " J in the dynamo, " + inCable + " J in the cable, "
                                + unburnt + " mB unburnt, " + remaining + " paid ticks and " + inPipe + " mB in the pipe");
            }
            for (var bank : banks) {
                LogUtils.getLogger().info("MKE_IE_FUEL_QA: {} delivered exactly {} J from 1,000 mB",
                        bank.fuel().name(), bank.fuel().joules());
            }
        }));
    }

    @GameTest(template = "phase2", batch = "immersiveFluidIntegration", timeoutTicks = 103)
    public static void hempUsesOriginalSeedAndKeepsThePaidCatalystSample(GameTestHelper test) {
        var level = test.getLevel();
        var enabled = ModList.get().isLoaded("immersiveengineering");
        var recipe = id("cultivation/hemp");
        test.assertTrue(level.getRecipeManager().byKey(recipe).isPresent() == enabled, "Hemp processing must follow the mod condition");
        if (!enabled) {
            test.succeed();
            return;
        }
        var pos = origin(test, 294);
        level.setBlockAndUpdate(pos, OrganicInfuserBlocks.Variant.MACHINE.block().defaultBlockState());
        var tile = (OrganicInfuserTile) level.getBlockEntity(pos);
        var fluidSide = RelativeSide.BACK.getDirection(tile.getDirection());
        var water = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, fluidSide);
        test.assertTrue(water != null && water.fill(new FluidStack(Fluids.WATER, 250), FluidAction.EXECUTE) == 250
                        && port(test, tile, RelativeSide.LEFT).insertItem(0, stack("immersiveengineering:seed", 1), false).isEmpty()
                        && port(test, tile, RelativeSide.RIGHT).insertItem(0, new ItemStack(Items.BONE_MEAL), false).isEmpty(),
                "Existing sided automation must accept the actual hemp, water and nutrient");
        tile.energy().setEnergy(240);
        test.runAfterDelay(14, () -> {
            var saved = tile.saveWithFullMetadata(level.registryAccess());
            String workKey = "mekenthalpy_organic_infusing_work";
            var work = saved.getCompound(workKey);
            var sample = work.getCompound("sample");
            test.assertTrue(work.getInt("ticks") == 10 && work.getString("recipe").equals(recipe.toString())
                            && sample.getInt("harvest") >= 2 && sample.getInt("harvest") <= 3
                            && sample.getInt("seed_return") >= 1 && sample.getInt("seed_return") <= 2
                            && tile.energy().getEnergy() == 0,
                    "Hemp must save its exact first paid sample and the expected catalyst bounds");
            var restored = (OrganicInfuserTile) BlockEntity.loadStatic(pos, tile.getBlockState(), saved, level.registryAccess());
            level.setBlockEntity(restored);
            test.assertTrue(restored.saveWithoutMetadata(level.registryAccess()).getCompound(workKey).equals(work),
                    "The trace must preserve the real optional hemp recipe and all its decisions");
            restored.energy().setEnergy(1_680);
            test.runAfterDelay(76, () -> {
                var output = port(test, restored, RelativeSide.FRONT);
                test.assertTrue(ItemStack.matches(output.getStackInSlot(0), stack("immersiveengineering:hemp_fiber", sample.getInt("harvest")))
                                && ItemStack.matches(output.getStackInSlot(1), stack("immersiveengineering:seed", sample.getInt("seed_return")))
                                && port(test, restored, RelativeSide.LEFT).getStackInSlot(0).isEmpty() && restored.liquid().isEmpty()
                                && port(test, restored, RelativeSide.RIGHT).getStackInSlot(0).getCount()
                                    == (sample.getBoolean("consume_nutrient") ? 0 : 1)
                                && restored.energy().getEnergy() == 0,
                        "The original hemp and seed IDs must settle exactly with the stored co-product and nutrient sample");
                test.succeed();
            });
        });
    }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow(), count);
    }

    private static IItemHandler port(GameTestHelper test, OrganicInfuserTile tile, RelativeSide side) {
        var handler = test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
        test.assertTrue(handler != null, "The natural item port must exist on " + side);
        return handler;
    }

    private static BlockPos origin(GameTestHelper test, int height) {
        var reference = test.absolutePos(new BlockPos(1, 1, 1));
        var chunk = new ChunkPos(reference);
        return new BlockPos(chunk.getMinBlockX() + 4, reference.getY() + height, chunk.getMinBlockZ() + 4);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mekenthalpy", "integration/immersiveengineering/" + path);
    }

    private record Fuel(String name, String namespace, long joules) {
    }

    private record FuelBank(Fuel fuel, BufferTile reservoir, CombustionDynamoTile dynamo, BlockPos pipePos, long initialEnergy) {
    }
}
