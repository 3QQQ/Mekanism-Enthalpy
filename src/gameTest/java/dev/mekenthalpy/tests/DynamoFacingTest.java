package dev.mekenthalpy.tests;

import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.DynamoBlock;
import dev.mekenthalpy.machine.CombustionDynamoBlocks.Variant;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class DynamoFacingTest {
    @GameTest(template = "phase2", batch = "dynamoFacing", timeoutTicks = 60)
    public static void allDynamoVariantsUseTheirCoilAndOtherFiveFuelFaces(GameTestHelper test) {
        var level = test.getLevel();
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        var origin = test.absolutePos(new BlockPos(1, 25, 1));
        player.setPos(Vec3.atBottomCenterOf(origin.above(2)));
        for (var variant : Variant.values()) {
            var item = new ItemStack(variant.block());
            for (var look : Direction.values()) {
                var pos = origin.offset(variant.ordinal() * 3, 0, look.ordinal() * 3);
                player.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition().add(Vec3.atLowerCornerOf(look.getNormal()).scale(4)));
                boolean underwater = variant == Variant.LAVA && look == Direction.DOWN;
                if (underwater) {
                    level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
                }
                var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                var state = variant.block().getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, item, hit));
                test.assertTrue(state != null && DynamoBlock.coilSide(state) == look.getOpposite(),
                        variant + " must give the expected coil side when looking " + look);
                test.assertTrue(state.getValue(BlockStateProperties.WATERLOGGED) == underwater, "Only the underwater placement should be waterlogged");
                level.setBlockAndUpdate(pos, state);
                test.assertTrue(level.getFluidState(pos).is(FluidTags.WATER) == underwater, "A waterlogged dynamo must preserve the block's water");
                var tile = (CombustionDynamoTile) level.getBlockEntity(pos);
                tile.energy().setEnergy(1_000);
                for (var side : Direction.values()) {
                    var energy = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
                    boolean coil = side == DynamoBlock.coilSide(state);
                    test.assertTrue((energy != null && energy.extractEnergy(40, true) == 40) == coil,
                            variant + " must expose energy only at its coil when freshly placed: " + look + "/" + side);
                    test.assertTrue(acceptsFuel(test, tile, side) != coil,
                            variant + " must expose its fuel input on the other five faces: " + look + "/" + side);
                }
            }
        }
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "dynamoVerticalCable", timeoutTicks = 70)
    public static void coilsSendEnergyThroughActualMekCablesAboveAndBelow(GameTestHelper test) {
        var level = test.getLevel();
        var origin = test.absolutePos(new BlockPos(1, 16, 1));
        var upPos = origin;
        var downPos = origin.east(4);
        var dynamo = Variant.SOLID.block().defaultBlockState();
        level.setBlockAndUpdate(upPos, dynamo.setValue(BlockStateProperties.FACING, Direction.DOWN));
        level.setBlockAndUpdate(downPos, dynamo.setValue(BlockStateProperties.FACING, Direction.UP));
        var up = (CombustionDynamoTile) level.getBlockEntity(upPos);
        var down = (CombustionDynamoTile) level.getBlockEntity(downPos);
        up.energy().setEnergy(2_400);
        down.energy().setEnergy(1_200);
        var above = CombustionDynamoIntegrationTest.attachEnergyCube(test, up);
        var below = CombustionDynamoIntegrationTest.attachEnergyCube(test, down);
        test.runAfterDelay(40, () -> {
            test.assertTrue(above.getEnergyContainer().getEnergy() == 2_400 && below.getEnergyContainer().getEnergy() == 1_200
                            && up.energy().isEmpty() && down.energy().isEmpty(),
                    "Only the vertical coil should send the exact amount through its actual MEK cable");
            test.succeed();
        });
    }

    private static boolean acceptsFuel(GameTestHelper test, CombustionDynamoTile tile, Direction side) {
        var level = test.getLevel();
        if (tile.usesFluid()) {
            var port = level.getCapability(Capabilities.FluidHandler.BLOCK, tile.getBlockPos(), side);
            var sample = tile.isReactant() ? new FluidStack(Fluids.WATER, 1_000)
                    : tile.variant() == Variant.LAVA ? new FluidStack(Fluids.LAVA, 1_000) : EnthalpyFluids.TREE_OIL.asStack(1_000);
            return port != null && port.fill(sample, FluidAction.SIMULATE) == sample.getAmount();
        }
        var port = level.getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side);
        var sample = switch (tile.variant()) {
            case FOOD -> new ItemStack(Items.APPLE);
            case GEM -> new ItemStack(Items.DIAMOND);
            case COIN -> EnthalpyItems.COPPER_COIN.toStack();
            case ENCHANTED -> new ItemStack(Items.EXPERIENCE_BOTTLE);
            default -> new ItemStack(Items.COAL);
        };
        if (port != null) {
            for (int slot = 0; slot < port.getSlots(); slot++) {
                if (port.insertItem(slot, sample, true).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }
}
