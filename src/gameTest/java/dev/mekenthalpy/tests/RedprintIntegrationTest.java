package dev.mekenthalpy.tests;

import dev.mekenthalpy.item.portable.PortableEquipment;
import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.machine.FluidTransposerBlocks.Variant;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import java.util.function.Consumer;
import mekanism.api.RelativeSide;
import mekanism.api.security.SecurityMode;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class RedprintIntegrationTest {
    private static final BlockPos SOURCE = new BlockPos(0, 1, 1);
    private static final BlockPos TARGET = new BlockPos(2, 1, 1);

    @GameTest(template = "phase2", batch = "nativeConfigCard")
    public static void inductionAndPulverizingSettingsOnlyTransferWithinTheSameFamily(GameTestHelper test) {
        var furnace = InductionReclaimerBlocks.Variant.BASIC.block();
        var mill = InductionReclaimerBlocks.Variant.ADVANCED_PULVERIZING.block();
        test.setBlock(SOURCE, furnace);
        test.setBlock(TARGET, mill);
        InductionReclaimerTile source = test.getBlockEntity(SOURCE);
        InductionReclaimerTile target = test.getBlockEntity(TARGET);
        test.assertTrue(source.isConfigurationDataCompatible(InductionReclaimerBlocks.Variant.ULTIMATE.block())
                        && target.isConfigurationDataCompatible(InductionReclaimerBlocks.Variant.PULVERIZER.block())
                        && !source.isConfigurationDataCompatible(mill) && !target.isConfigurationDataCompatible(furnace),
                "Different machine families must not share the third input or sorting configuration");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "nativeConfigCard")
    public static void nativeMekCardCopiesOrientationRelativeSettingsAcrossMkeFactoryTiers(GameTestHelper test) {
        var level = test.getLevel();
        var source = transposer(test, SOURCE, Variant.MACHINE, Direction.NORTH);
        var target = transposer(test, TARGET, Variant.ADVANCED, Direction.EAST);
        target.setSorting(true);
        configure(source);
        source.inputTank().setStack(new FluidStack(Fluids.WATER, 1_000));
        source.energy().setEnergy(3_100);
        target.inputTank(4).setStack(new FluidStack(Fluids.WATER, 250));
        target.energy().setEnergy(1_700);
        target.getInventorySlots(null).get(0).setStack(new ItemStack(Items.GLASS_BOTTLE, 2));
        var player = player(test);
        try {
            var card = MekanismItems.CONFIGURATION_CARD.asStack();
            player.setItemInHand(InteractionHand.MAIN_HAND, card);
            player.setShiftKeyDown(true);
            test.assertTrue(click(player, source.getBlockPos(), Direction.UP).consumesAction()
                            && card.get(MekanismDataComponents.CONFIGURATION_DATA) != null,
                    "The native item must see the configuration capability on an MKE base machine");
            player.setShiftKeyDown(false);
            test.assertTrue(click(player, target.getBlockPos(), Direction.UP).consumesAction() && configured(target),
                    "The native card must paste redstone, sided ports and ejection into a different tier");
            test.assertTrue(target.isSorting() && target.getDirection() == Direction.EAST && target.energy().getEnergy() == 1_700
                            && target.inputTank(4).getFluidAmount() == 250 && target.inputTank(0).isEmpty()
                            && target.getInventorySlots(null).get(0).getStack().getCount() == 2
                            && source.inputTank().getFluidAmount() == 1_000 && source.energy().getEnergy() == 3_100,
                    "A single-machine card must preserve factory sorting, facing, items, energy and separate fluid tanks");
            test.succeed();
        } finally {
            remove(player);
        }
    }

    @GameTest(template = "phase2", batch = "redprintPlace", timeoutTicks = 120)
    public static void aSavedRedprintAppliesOnOrdinaryOffhandPlacementAndKeepsItsData(GameTestHelper test) {
        var level = test.getLevel();
        var source = transposer(test, SOURCE, Variant.ADVANCED, Direction.NORTH);
        source.setSorting(true);
        configure(source);
        var pos = test.absolutePos(TARGET);
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var player = player(test);
        try {
            var item = captured(test, player, source.getBlockPos());
            var saved = ItemStack.parse(level.registryAccess(), item.save(level.registryAccess())).orElseThrow();
            var snapshot = saved.get(MekanismDataComponents.CONFIGURATION_DATA).copy();
            player.setItemInHand(InteractionHand.OFF_HAND, saved);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Variant.BASIC.block()));
            var placement = click(player, pos.below(), Direction.UP);
            test.assertTrue(placement.consumesAction()
                            && level.getBlockEntity(pos) instanceof FluidTransposerTile,
                    "The ordinary block item must place the factory. Got " + placement + " with " + level.getBlockState(pos));
            test.runAfterDelay(12, () -> {
                try {
                    var placed = (FluidTransposerTile) level.getBlockEntity(pos);
                    test.assertTrue(configured(placed) && placed.isSorting() && placed.inputTank().isEmpty() && placed.energy().getEnergy() == 0,
                            "A redprint from another factory tier must carry sorting and the other settings without the inventory");
                    test.assertTrue(saved.getCount() == 1 && snapshot.equals(saved.get(MekanismDataComponents.CONFIGURATION_DATA))
                                    && player.getUUID().equals(placed.getOwnerUUID()),
                            "Automatic placement must leave the reusable card stored and the machine owned by its placer");
                    var buffer = SolidProcessorBlocks.Variant.CENTRIFUGE.block().defaultBlockState();
                    level.setBlockAndUpdate(pos.east(), buffer);
                    player.setItemInHand(InteractionHand.MAIN_HAND, saved);
                    player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    test.assertTrue(click(player, pos.east(), Direction.UP) == InteractionResult.FAIL,
                            "A different machine's settings must refuse to apply");
                    player.setShiftKeyDown(true);
                    saved.getItem().use(level, player, InteractionHand.MAIN_HAND);
                    test.assertTrue(saved.get(MekanismDataComponents.CONFIGURATION_DATA) == null,
                            "Sneak-use in the air must clear the persisted config component");
                    test.succeed();
                } finally {
                    remove(player);
                }
            });
        } catch (RuntimeException | Error failure) {
            remove(player);
            throw failure;
        }
    }

    @GameTest(template = "phase2", batch = "redprintSafety", timeoutTicks = 120)
    public static void protectedCanceledAndReplacedTargetsDoNotReceiveConfiguration(GameTestHelper test) {
        var level = test.getLevel();
        var source = transposer(test, SOURCE, Variant.MACHINE, Direction.WEST);
        configure(source);
        var player = player(test);
        try {
            var card = captured(test, player, source.getBlockPos());
            var protectedTile = transposer(test, TARGET, Variant.MACHINE, Direction.NORTH);
            var owner = player(test);
            try {
                protectedTile.getSecurity().setOwnerUUID(owner.getUUID());
                protectedTile.getSecurity().setMode(SecurityMode.PRIVATE);
            } finally {
                remove(owner);
            }
            test.assertTrue(click(player, protectedTile.getBlockPos(), Direction.UP) == InteractionResult.FAIL && !configured(protectedTile),
                    "A private machine must reject a visitor's manual paste");
            var pos = protectedTile.getBlockPos();
            level.removeBlock(pos, false);
            level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
            player.setItemInHand(InteractionHand.OFF_HAND, card);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Variant.MACHINE.block()));
            Consumer<BlockEvent.EntityPlaceEvent> cancel = event -> {
                if (event.getEntity() == player && event.getPos().equals(pos)) {
                    event.setCanceled(true);
                }
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
            try {
                test.assertTrue(click(player, pos.below(), Direction.UP) == InteractionResult.FAIL && level.isEmptyBlock(pos),
                        "Canceled placement must roll back before Redprint configuration is applied");
            } finally {
                NeoForge.EVENT_BUS.unregister(cancel);
            }
            test.assertTrue(click(player, pos.below(), Direction.UP).consumesAction(), "A subsequent permitted placement must succeed");
            var discarded = level.getBlockEntity(pos);
            level.removeBlock(pos, false);
            var replacement = transposer(test, TARGET, Variant.MACHINE, Direction.NORTH);
            test.assertTrue(discarded != replacement, "The replacement must have a different block entity");
            test.runAfterDelay(12, () -> {
                try {
                    test.assertTrue(!configured(replacement) && replacement.getControlType() == RedstoneControl.DISABLED,
                            "Neither queued placement may touch a replacement tile at the same coordinates");
                    test.succeed();
                } finally {
                    remove(player);
                }
            });
        } catch (RuntimeException | Error failure) {
            remove(player);
            throw failure;
        }
    }

    @GameTest(template = "phase2", batch = "redprintBuffer")
    public static void redprintCopiesBufferRulesButNeverReplacesOccupiedStock(GameTestHelper test) {
        test.setBlock(SOURCE, BufferBlocks.Variant.ITEMS.block());
        test.setBlock(TARGET, BufferBlocks.Variant.ITEMS.block());
        BufferTile source = test.getBlockEntity(SOURCE);
        BufferTile target = test.getBlockEntity(TARGET);
        var sample = new ItemStack(Items.COPPER_INGOT);
        sample.set(DataComponents.CUSTOM_NAME, Component.literal("Line A"));
        source.configureStock(0, sample, 14);
        source.configureStock(1, new ItemStack(Items.IRON_INGOT), 27);
        var player = player(test);
        try {
            captured(test, player, source.getBlockPos());
            target.getInventorySlots(null).getFirst().setStack(new ItemStack(Items.DIAMOND, 6));
            click(player, target.getBlockPos(), Direction.UP);
            test.assertTrue(target.stockFilter(0).isEmpty() && target.stockFilter(1).isEmpty() && target.stockCount(0) == 6,
                    "An incompatible occupied bay must keep both existing stock rules and its physical items");
            target.getInventorySlots(null).getFirst().setStack(ItemStack.EMPTY);
            click(player, target.getBlockPos(), Direction.UP);
            test.assertTrue(ItemStack.isSameItemSameComponents(sample, target.stockFilter(0)) && target.stockTarget(0) == 14
                            && target.stockFilter(1).is(Items.IRON_INGOT) && target.stockTarget(1) == 27
                            && target.stockCount(0) == 0 && target.stockCount(1) == 0,
                    "An empty cabinet accepts both ghost filters and target counts and gains no physical inventory");

            var nativePos = test.absolutePos(SOURCE.above());
            var nativeTarget = test.absolutePos(TARGET.above());
            var world = test.getLevel();
            world.setBlockAndUpdate(nativePos, MekanismBlocks.ENERGIZED_SMELTER.get().defaultBlockState());
            world.setBlockAndUpdate(nativeTarget, MekanismBlocks.ENERGIZED_SMELTER.get().defaultBlockState());
            var from = (TileEntityEnergizedSmelter) world.getBlockEntity(nativePos);
            var to = (TileEntityEnergizedSmelter) world.getBlockEntity(nativeTarget);
            from.setControlType(RedstoneControl.HIGH);
            captured(test, player, nativePos);
            test.assertTrue(click(player, nativeTarget, Direction.UP).consumesAction() && to.getControlType() == RedstoneControl.HIGH,
                    "Redprint must interoperate with Mekanism's own electrical smelter via the same capability");
            test.succeed();
        } finally {
            remove(player);
        }
    }

    private static FluidTransposerTile transposer(GameTestHelper test, BlockPos relative, Variant variant, Direction direction) {
        var pos = test.absolutePos(relative);
        test.getLevel().setBlockAndUpdate(pos, variant.block().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction));
        return (FluidTransposerTile) test.getLevel().getBlockEntity(pos);
    }

    private static void configure(FluidTransposerTile tile) {
        var fluids = tile.getConfig().getConfig(TransmissionType.FLUID);
        fluids.setDataType(DataType.INPUT, RelativeSide.TOP);
        fluids.setDataType(DataType.NONE, RelativeSide.BACK);
        fluids.setEjecting(true);
        tile.getConfig().getConfig(TransmissionType.ITEM).setDataType(DataType.OUTPUT, RelativeSide.LEFT);
        tile.setControlType(RedstoneControl.HIGH);
    }

    private static boolean configured(FluidTransposerTile tile) {
        var fluids = tile.getConfig().getConfig(TransmissionType.FLUID);
        return tile.getControlType() == RedstoneControl.HIGH && fluids.isEjecting()
                && fluids.getDataType(RelativeSide.TOP) == DataType.INPUT && fluids.getDataType(RelativeSide.BACK) == DataType.NONE
                && tile.getConfig().getConfig(TransmissionType.ITEM).getDataType(RelativeSide.LEFT) == DataType.OUTPUT;
    }

    @SuppressWarnings("removal")
    private static ServerPlayer player(GameTestHelper test) {
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.getAbilities().instabuild = false;
        return player;
    }

    private static ItemStack captured(GameTestHelper test, ServerPlayer player, BlockPos source) {
        var redprint = PortableEquipment.REDPRINT.toStack();
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, redprint);
        test.assertTrue(click(player, source, Direction.UP).consumesAction()
                        && redprint.has(MekanismDataComponents.CONFIGURATION_DATA),
                "An empty Redprint must capture on ordinary right-click before the machine opens its GUI");
        return redprint;
    }

    private static InteractionResult click(ServerPlayer player, BlockPos pos, Direction face) {
        player.setPos(Vec3.atBottomCenterOf(pos.offset(1, 0, 1)));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.49)), face, pos, false);
        return player.gameMode.useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    private static void remove(ServerPlayer player) {
        player.closeContainer();
        player.getServer().getPlayerList().remove(player);
    }
}
