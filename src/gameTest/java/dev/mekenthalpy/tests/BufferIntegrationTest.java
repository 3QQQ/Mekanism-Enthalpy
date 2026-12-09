package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.BufferBlocks.Variant;
import dev.mekenthalpy.machine.BufferTile;
import java.util.function.Predicate;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.WorldUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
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
public final class BufferIntegrationTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "phase2", timeoutTicks = 200)
    public static void itemCompartmentsSendSeparateStocksOnlyWhenSignalAllowsDispatch(GameTestHelper test) {
        var buffer = place(test, Variant.ITEMS);
        var level = test.getLevel();
        var pos = buffer.getBlockPos();
        var facing = buffer.getDirection();
        var left = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(facing));
        var right = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(facing));
        var front = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(facing));
        var back = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, RelativeSide.BACK.getDirection(facing));
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:material_buffer")).isPresent()
                        && left != null && right != null && front != null && back != null
                        && left.getSlots() == 4 && right.getSlots() == 4
                        && left.insertItem(0, new ItemStack(Items.IRON_INGOT, 40), false).isEmpty()
                        && right.insertItem(0, new ItemStack(Items.GOLD_INGOT, 7), false).isEmpty()
                        && left.extractItem(0, 1, false).isEmpty()
                        && front.insertItem(0, new ItemStack(Items.IRON_INGOT), false).is(Items.IRON_INGOT)
                        && front.getStackInSlot(0).is(Items.IRON_INGOT) && back.getStackInSlot(0).is(Items.GOLD_INGOT),
                "Each compartment must offer four slots through its own input and output capabilities");
        var chestOne = itemOutput(test, buffer, RelativeSide.FRONT);
        var chestTwo = itemOutput(test, buffer, RelativeSide.BACK);
        buffer.setControlType(RedstoneControl.HIGH);
        buffer.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
        test.runAfterDelay(32, () -> {
            test.assertTrue(buffer.getControlType() == RedstoneControl.HIGH && chestOne.isEmpty() && chestTwo.isEmpty()
                            && front.getStackInSlot(0).getCount() == 40 && back.getStackInSlot(0).getCount() == 7,
                    "Configured redstone control must hold passive stock until powered");
            level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            test.runAfterDelay(115, () -> {
                test.assertTrue(chestOne.countItem(Items.IRON_INGOT) == 40 && chestOne.countItem(Items.GOLD_INGOT) == 0
                                && chestTwo.countItem(Items.GOLD_INGOT) == 7 && chestTwo.countItem(Items.IRON_INGOT) == 0
                                && front.getStackInSlot(0).isEmpty() && back.getStackInSlot(0).isEmpty(),
                        "The two native transporter branches must receive exactly their own stock after the signal");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 145)
    public static void fullReservoirsStayIsolatedAndMeterTheirOwnMechanicalPipes(GameTestHelper test) {
        var buffer = place(test, Variant.FLUIDS);
        var level = test.getLevel();
        var pos = buffer.getBlockPos();
        var facing = buffer.getDirection();
        var left = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.LEFT.getDirection(facing));
        var right = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.RIGHT.getDirection(facing));
        var front = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, RelativeSide.FRONT.getDirection(facing));
        test.assertTrue(level.getRecipeManager().byKey(ResourceLocation.parse("mekenthalpy:dual_reservoir")).isPresent()
                        && left != null && right != null && front != null && left.getTanks() == 1 && right.getTanks() == 1
                        && left.fill(new FluidStack(Fluids.WATER, 16_050), FluidAction.EXECUTE) == 16_000
                        && right.fill(new FluidStack(Fluids.LAVA, 3_000), FluidAction.EXECUTE) == 3_000
                        && right.fill(new FluidStack(Fluids.WATER, 50), FluidAction.EXECUTE) == 0
                        && left.drain(100, FluidAction.EXECUTE).isEmpty()
                        && front.fill(new FluidStack(Fluids.WATER, 50), FluidAction.EXECUTE) == 0
                        && front.drain(100, FluidAction.SIMULATE).getAmount() == 100
                        && buffer.tank(0).getFluidAmount() == 16_000,
                "Each side must hold only its own tank, respect capacity and avoid mutation on simulation");
        var water = fluidOutput(test, buffer, RelativeSide.FRONT);
        var lava = fluidOutput(test, buffer, RelativeSide.BACK);
        test.runAfterDelay(12, () -> {
            test.assertTrue(water.tank(0).isEmpty() && lava.tank(0).isEmpty(), "Idle cabinets must wait for auto output to be enabled");
            buffer.getConfig().getConfig(TransmissionType.FLUID).setEjecting(true);
            test.runAfterDelay(4, () -> {
                int sentWater = 16_000 - buffer.tank(0).getFluidAmount();
                int sentLava = 3_000 - buffer.tank(1).getFluidAmount();
                test.assertTrue(sentWater == sentLava && sentWater > 0 && sentWater <= 4 * BufferTile.FLUID_EJECT_RATE,
                        "Each tank must use its own limited outlet budget");
                test.runAfterDelay(85, () -> {
                    test.assertTrue(buffer.tank(0).isEmpty() && buffer.tank(1).isEmpty()
                                    && water.tank(0).getFluid().is(Fluids.WATER) && water.tank(0).getFluidAmount() == 16_000
                                    && lava.tank(0).getFluid().is(Fluids.LAVA) && lava.tank(0).getFluidAmount() == 3_000
                                    && water.tank(1).isEmpty() && lava.tank(1).isEmpty(),
                            "Both original fluid totals must reach the correct Mekanism pipelines");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", timeoutTicks = 100)
    public static void dismantlingAndPlacingBothStorageBlocksKeepsOnlyOneCopy(GameTestHelper test) {
        var items = place(test, Variant.ITEMS);
        var level = test.getLevel();
        var liquidPos = new BlockPos(2, 1, 0);
        test.setBlock(liquidPos, Variant.FLUIDS.block());
        BufferTile fluids = test.getBlockEntity(liquidPos);
        items.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.IRON_INGOT, 31));
        items.getInventorySlots(null).get(4).setStack(new ItemStack(Items.GOLD_INGOT, 17));
        fluids.tank(0).setStack(new FluidStack(Fluids.WATER, 1_375));
        fluids.tank(1).setStack(new FluidStack(Fluids.LAVA, 625));
        items.setControlType(RedstoneControl.HIGH);

        var restoredItems = (BufferTile) dismantleAndPlace(test, items);
        var restoredFluids = (BufferTile) dismantleAndPlace(test, fluids);
        test.assertTrue(restoredItems.getInventorySlots(null).size() == 8
                        && ItemStack.matches(restoredItems.getInventorySlots(null).getFirst().getStack(), new ItemStack(Items.IRON_INGOT, 31))
                        && ItemStack.matches(restoredItems.getInventorySlots(null).get(4).getStack(), new ItemStack(Items.GOLD_INGOT, 17))
                        && restoredItems.getControlType() == RedstoneControl.HIGH
                        && restoredFluids.tank(0).getFluid().is(Fluids.WATER) && restoredFluids.tank(0).getFluidAmount() == 1_375
                        && restoredFluids.tank(1).getFluid().is(Fluids.LAVA) && restoredFluids.tank(1).getFluidAmount() == 625,
                "Moving a cabinet must preserve exact contents, bank assignment, and redstone mode");
        test.succeed();
    }

    private static BufferTile place(GameTestHelper test, Variant variant) {
        test.setBlock(MACHINE, variant.block());
        return test.getBlockEntity(MACHINE);
    }

    private static ChestBlockEntity itemOutput(GameTestHelper test, BufferTile source, RelativeSide outlet) {
        var level = test.getLevel();
        var direction = outlet.getDirection(source.getDirection());
        var pos = source.getBlockPos().relative(direction, 2);
        level.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(source.getBlockPos().relative(direction), MekanismBlocks.BASIC_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
        return (ChestBlockEntity) level.getBlockEntity(pos);
    }

    private static BufferTile fluidOutput(GameTestHelper test, BufferTile source, RelativeSide outlet) {
        var level = test.getLevel();
        var direction = outlet.getDirection(source.getDirection());
        var pos = source.getBlockPos().relative(direction, 2);
        level.setBlockAndUpdate(pos, Variant.FLUIDS.block().defaultBlockState());
        var sink = (BufferTile) level.getBlockEntity(pos);
        var sides = sink.getConfig().getConfig(TransmissionType.FLUID);
        for (var side : RelativeSide.values()) {
            sides.setDataType(side.getDirection(sink.getDirection()) == direction.getOpposite() ? DataType.INPUT_1 : DataType.NONE, side);
        }
        level.setBlockAndUpdate(source.getBlockPos().relative(direction), MekanismBlocks.BASIC_MECHANICAL_PIPE.get().defaultBlockState());
        return sink;
    }

    @SuppressWarnings("removal")
    static BlockEntity dismantleAndPlace(GameTestHelper test, TileEntityMekanism buffer) {
        var level = test.getLevel();
        var pos = buffer.getBlockPos();
        var state = buffer.getBlockState();
        var expected = state.getBlock().asItem();
        Predicate<ItemEntity> owned = item -> item.blockPosition().distManhattan(pos) <= 1;
        WorldUtils.dismantleBlock(state, level, pos, buffer, null, new ItemStack(Items.DIAMOND_PICKAXE));
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1), owned);
        test.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(expected) && drops.getFirst().getItem().getCount() == 1,
                "Dismantling must yield one carried block and no loose contents");
        var drop = drops.getFirst();
        var item = drop.getItem().copy();
        drop.discard();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        try {
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
            var ground = pos.below();
            level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, item);
            var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false);
            test.assertTrue(((BlockItem) item.getItem()).place(new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit))).consumesAction(),
                    "The carried block must be placeable by the actual block item");
            return level.getBlockEntity(pos);
        } finally {
            level.getServer().getPlayerList().remove(player);
        }
    }
}
