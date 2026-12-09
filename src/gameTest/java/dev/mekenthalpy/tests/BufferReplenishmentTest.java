package dev.mekenthalpy.tests;

import dev.mekenthalpy.machine.BufferBlocks.Variant;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.menu.BufferMenu;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.RelativeSide;
import mekanism.common.lib.transmitter.ConnectionType;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.transmitter.TileEntityLogisticalTransporter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder("mekenthalpytest")
@PrefixGameTestTemplate(false)
public final class BufferReplenishmentTest {
    private static final BlockPos MACHINE = new BlockPos(0, 1, 0);

    @GameTest(template = "phase2", batch = "bufferSlotRules", timeoutTicks = 320)
    public static void nativePipesReleaseAnIndexedBatchOnlyWhenEveryQuotaIsPresent(GameTestHelper test) {
        var buffer = place(test);
        var plainIron = new ItemStack(Items.IRON_INGOT);
        var markedIron = namedIron("Marked");
        var spareIron = namedIron("Spare");
        var gold = new ItemStack(Items.GOLD_INGOT);
        test.assertTrue(buffer.configurePerSlot(0, true) && buffer.configureStock(0, 0, plainIron, 7)
                        && buffer.configureStock(0, 1, gold, 5) && buffer.configureStock(0, 2, markedIron, 3)
                        && buffer.configureBatchMode(0, true) && buffer.configureStock(1, new ItemStack(Items.REDSTONE), 4),
                "The left bay must accept three physical quotas while the right bay still uses its old rule");
        var source = attachSource(test, buffer, RelativeSide.LEFT);
        var right = attachSource(test, buffer, RelativeSide.RIGHT);
        var sink = attachTransporter(test, buffer, RelativeSide.FRONT, false);
        source.setItem(0, plainIron.copyWithCount(15));
        source.setItem(1, gold.copyWithCount(4));
        source.setItem(2, markedIron.copyWithCount(9));
        source.setItem(3, spareIron.copyWithCount(7));
        right.setItem(0, new ItemStack(Items.REDSTONE, 13));
        buffer.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
        test.runAfterDelay(135, () -> {
            test.assertTrue(buffer.stockCount(0, 0) == 7 && buffer.stockCount(0, 1) == 4 && buffer.stockCount(0, 2) == 3
                            && buffer.stockCount(0, 3) == 0 && !buffer.stockReleasing(0) && sink.isEmpty()
                            && source.getItem(0).getCount() == 8 && source.getItem(2).getCount() == 6 && source.getItem(3).getCount() == 7
                            && buffer.stockCount(1) == 4 && right.countItem(Items.REDSTONE) == 9,
                    "The incomplete gold quota must hold the other parts of the batch, with unmatched components and surplus left in the source");
            source.setItem(1, gold.copyWithCount(4));
            test.runAfterDelay(150, () -> {
                int receivedPlain = 0;
                int receivedMarked = 0;
                for (int slot = 0; slot < sink.getContainerSize(); slot++) {
                    var stack = sink.getItem(slot);
                    if (ItemStack.isSameItemSameComponents(stack, plainIron)) {
                        receivedPlain += stack.getCount();
                    } else if (ItemStack.isSameItemSameComponents(stack, markedIron)) {
                        receivedMarked += stack.getCount();
                    }
                }
                test.assertTrue(receivedPlain == 7 && receivedMarked == 3 && sink.countItem(Items.GOLD_INGOT) == 5
                                && buffer.stockCount(0, 0) == 7 && buffer.stockCount(0, 1) == 3 && buffer.stockCount(0, 2) == 3
                                && !buffer.stockReleasing(0) && source.getItem(0).getCount() == 1
                                && source.getItem(2).getCount() == 3 && source.getItem(3).getCount() == 7
                                && buffer.stockCount(1) == 4 && right.countItem(Items.REDSTONE) == 9,
                        "The actual pipes must send each part of one exact batch then refill independent slots without crossing partitions");
                test.succeed();
            });
        });
    }

    @GameTest(template = "phase2", batch = "bufferSlotRules")
    @SuppressWarnings("removal")
    public static void itemOnlyRulesKeepStackComponentsAndIndexedProgressWhenMoved(GameTestHelper test) {
        var buffer = place(test);
        var level = test.getLevel();
        var pos = buffer.getBlockPos();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        var menu = new BufferMenu(1, player.getInventory(), buffer);
        player.containerMenu = menu;
        try {
            var plain = new ItemStack(Items.IRON_INGOT, 2);
            var marked = namedIron("Marked").copyWithCount(4);
            test.assertTrue(buffer.configureStock(0, new ItemStack(Items.LAPIS_LAZULI), 18)
                            && menu.clickMenuButton(player, BufferMenu.slotModeButton(0)) && buffer.stockPerSlot(0),
                    "The actual menu must switch modes while retaining the shared quota");
            var gold = new ItemStack(Items.GOLD_INGOT);
            var right = port(test, buffer, RelativeSide.RIGHT);
            test.assertTrue(buffer.configureStock(1, gold, 80) && buffer.configureBatchMode(1, true)
                            && right.insertItem(0, gold.copyWithCount(64), false).isEmpty()
                            && right.insertItem(1, gold.copyWithCount(7), false).isEmpty()
                            && menu.clickMenuButton(player, BufferMenu.slotModeButton(1)) && buffer.stockPerSlot(1)
                            && buffer.stockBatchMode(1) && !buffer.stockReleasing(1)
                            && buffer.stockTarget(1, 0) == 64 && buffer.stockTarget(1, 1) == 16
                            && port(test, buffer, RelativeSide.BACK).extractItem(0, 1, true).isEmpty(),
                    "Switching an old 71/80 pending batch must retain its total and keep the output locked");
            menu.setCarried(plain);
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.sampleButton(0, 0))
                            && menu.clickMenuButton(player, BufferMenu.sampleButton(0, 1))
                            && menu.clickMenuButton(player, BufferMenu.targetButton(0, 1, true, false))
                            && menu.getCarried().getCount() == 2 && buffer.stockTarget(0, 0) == 2 && buffer.stockTarget(0, 1) == 3
                            && !menu.clickMenuButton(player, BufferMenu.sampleButton(0)),
                    "Indexed samples take the cursor count without consuming it, and inactive shared buttons cannot change rules");
            var left = port(test, buffer, RelativeSide.LEFT);
            var front = port(test, buffer, RelativeSide.FRONT);
            test.assertTrue(left.insertItem(0, marked, false).getCount() == 4 && buffer.stockCount(0) == 0,
                    "Exact matching must reject differently named stacks");
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.matchButton(0)) && buffer.stockItemOnly(0)
                            && menu.clickMenuButton(player, BufferMenu.batchButton(0)),
                    "The actual menu must select item matching and batch release");
            test.assertTrue(left.insertItem(0, marked, false).getCount() == 2 && !buffer.stockReleasing(0)
                            && left.insertItem(1, plain, false).isEmpty()
                            && left.insertItem(1, marked, false).getCount() == 4
                            && left.insertItem(2, plain, false).getCount() == 2
                            && left.insertItem(1, plain, true).getCount() == 1 && buffer.stockCount(0) == 4,
                    "Item-only rules must preserve distinct components and keep unsampled slots closed, with simulation independent of stock");
            test.assertTrue(left.insertItem(1, plain, false).getCount() == 1 && buffer.stockReleasing(0)
                            && ItemStack.matches(front.extractItem(0, 1, false), marked.copyWithCount(1))
                            && buffer.stockCount(0, 0) == 1 && !buffer.configureItemOnly(0, false) && !buffer.configurePerSlot(0, false),
                    "The threshold in every slot opens the batch, while incompatible mode changes must leave the stored items alone");

            var data = buffer.saveWithoutMetadata(level.registryAccess());
            var copy = new BufferTile(pos, buffer.getBlockState());
            copy.setLevel(level);
            copy.loadWithComponents(data, level.registryAccess());
            test.assertTrue(copy.stockPerSlot(0) && copy.stockItemOnly(0) && copy.stockReleasing(0) && copy.stockCount(0) == 4
                            && copy.stockTarget(0) == 18 && copy.stockTarget(0, 1) == 3,
                    "Saving and loading must recover inactive shared settings, indexed quotas and the ongoing release");
            var receiverPos = pos.above(5);
            level.setBlockAndUpdate(receiverPos, Variant.ITEMS.block().defaultBlockState());
            var receiver = (BufferTile) level.getBlockEntity(receiverPos);
            receiver.setConfigurationData(level.registryAccess(), player, buffer.getConfigurationData(level.registryAccess(), player));
            test.assertTrue(receiver.stockPerSlot(0) && receiver.stockItemOnly(0) && receiver.stockBatchMode(0)
                            && receiver.stockTarget(0, 1) == 3 && !receiver.stockReleasing(0) && receiver.stockCount(0) == 0,
                    "Configuration copies quotas and matching policy without copying inventory or the active batch");
            menu.setCarried(ItemStack.EMPTY);
        } finally {
            menu.removed(player);
            player.containerMenu = player.inventoryMenu;
            level.getServer().getPlayerList().remove(player);
        }
        var placed = (BufferTile) BufferIntegrationTest.dismantleAndPlace(test, buffer);
        test.assertTrue(placed.stockPerSlot(0) && placed.stockItemOnly(0) && placed.stockReleasing(0) && placed.stockCount(0, 1) == 3
                        && placed.getInventorySlots(null).getFirst().getStack().has(DataComponents.CUSTOM_NAME),
                "Moving the actual cabinet must keep components, physical placement and the in-progress batch");
        test.succeed();
    }

    private static ItemStack namedIron(String name) {
        var stack = new ItemStack(Items.IRON_INGOT);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }

    @GameTest(template = "phase2", batch = "bufferBatchMode", timeoutTicks = 375)
    public static void nativeTransportersReleaseFullBatchesAndKeepTheTwoPipelinesIndependent(GameTestHelper test) {
        var buffer = place(test);
        test.assertTrue(buffer.configureStock(0, new ItemStack(Items.IRON_INGOT), 12) && buffer.configureBatchMode(0, true)
                        && buffer.configureStock(1, new ItemStack(Items.GOLD_INGOT), 8) && buffer.configureBatchMode(1, true),
                "Both actual buffer partitions must accept a batch rule");
        var ironSource = attachSource(test, buffer, RelativeSide.LEFT);
        var goldSource = attachSource(test, buffer, RelativeSide.RIGHT);
        var ironSink = attachTransporter(test, buffer, RelativeSide.FRONT, false);
        var goldSink = attachTransporter(test, buffer, RelativeSide.BACK, false);
        ironSource.setItem(0, new ItemStack(Items.IRON_INGOT, 7));
        goldSource.setItem(0, new ItemStack(Items.GOLD_INGOT, 16));
        for (int i = 1; i < goldSink.getContainerSize(); i++) {
            goldSink.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        goldSink.setItem(0, new ItemStack(Items.GOLD_INGOT, 61));
        buffer.getConfig().getConfig(TransmissionType.ITEM).setEjecting(true);
        test.runAfterDelay(110, () -> {
            test.assertTrue(buffer.stockCount(0) == 7 && !buffer.stockReleasing(0) && ironSink.isEmpty()
                            && buffer.stockCount(1) == 5 && buffer.stockReleasing(1) && goldSink.countItem(Items.GOLD_INGOT) == 64
                            && goldSource.countItem(Items.GOLD_INGOT) == 8,
                    "A partial target must stay closed while the other bay sends exactly the space available to its pipe");
            test.assertTrue(port(test, buffer, RelativeSide.FRONT).extractItem(0, 1, true).isEmpty()
                            && port(test, buffer, RelativeSide.BACK).extractItem(0, 2, true).getCount() == 2
                            && buffer.stockCount(1) == 5,
                    "Passive extraction and simulation must obey the same independent batch states as auto-ejection");
            ironSource.setItem(0, new ItemStack(Items.IRON_INGOT, 13));
            test.runAfterDelay(110, () -> {
                test.assertTrue(ironSink.countItem(Items.IRON_INGOT) == 12 && ironSource.isEmpty()
                                && buffer.stockCount(0) == 8 && !buffer.stockReleasing(0)
                                && buffer.stockCount(1) == 5 && goldSource.countItem(Items.GOLD_INGOT) == 8,
                        "Only the full iron batch may leave, then the remaining eight iron refill independently behind the closed latch");
                goldSink.setItem(0, ItemStack.EMPTY);
                test.runAfterDelay(110, () -> {
                    test.assertTrue(goldSink.countItem(Items.GOLD_INGOT) == 13 && goldSource.isEmpty() && buffer.stockCount(1) == 0
                                    && !buffer.stockReleasing(1) && buffer.stockCount(0) == 8 && ironSink.countItem(Items.IRON_INGOT) == 12,
                            "Clearing the blocked outlet must send five from the first batch then all eight of the next, with no extra items");
                    test.succeed();
                });
            });
        });
    }

    @GameTest(template = "phase2", batch = "bufferBatchMode")
    @SuppressWarnings("removal")
    public static void aPartialReleaseSurvivesSaveAndMovingAndConfigurationCopiesOnlyTheRule(GameTestHelper test) {
        var buffer = place(test);
        var level = test.getLevel();
        var pos = buffer.getBlockPos();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        var menu = new BufferMenu(1, player.getInventory(), buffer);
        player.containerMenu = menu;
        try {
            var iron = new ItemStack(Items.IRON_INGOT);
            var gold = new ItemStack(Items.GOLD_INGOT);
            test.assertTrue(!menu.clickMenuButton(player, BufferMenu.batchButton(0)), "A bay must have a sample before engaging batch mode");
            buffer.configureStock(0, iron, 8);
            buffer.configureStock(1, gold, 6);
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.batchButton(0)) && menu.clickMenuButton(player, BufferMenu.batchButton(1)),
                    "Both actual menu buttons independently switch modes");
            var left = port(test, buffer, RelativeSide.LEFT);
            var right = port(test, buffer, RelativeSide.RIGHT);
            var front = port(test, buffer, RelativeSide.FRONT);
            test.assertTrue(left.insertItem(0, iron.copyWithCount(8), true).isEmpty() && !buffer.stockReleasing(0) && buffer.stockCount(0) == 0,
                    "A simulated full insert cannot start a batch");
            test.assertTrue(left.insertItem(0, iron.copyWithCount(8), false).isEmpty() && buffer.stockReleasing(0)
                            && right.insertItem(0, gold.copyWithCount(3), false).isEmpty() && !buffer.stockReleasing(1),
                    "Only the actual complete quota must open release");
            test.assertTrue(front.extractItem(0, 3, false).getCount() == 3 && buffer.stockCount(0) == 5
                            && left.insertItem(0, iron, false).is(Items.IRON_INGOT)
                            && buffer.getInventorySlots(null).get(4).extractItem(1, Action.SIMULATE, AutomationType.MANUAL).is(Items.GOLD_INGOT),
                    "Partially draining a batch keeps input locked, while players retain manual inventory access");

            var data = buffer.saveWithoutMetadata(level.registryAccess());
            var copy = new BufferTile(pos, buffer.getBlockState());
            copy.setLevel(level);
            copy.loadWithComponents(data, level.registryAccess());
            test.assertTrue(copy.stockBatchMode(0) && copy.stockReleasing(0) && copy.stockCount(0) == 5
                            && copy.stockBatchMode(1) && !copy.stockReleasing(1) && copy.stockCount(1) == 3,
                    "NBT must restore an incomplete release and an incomplete fill distinctly");

            var receiverPos = pos.above(5);
            level.setBlockAndUpdate(receiverPos, Variant.ITEMS.block().defaultBlockState());
            var receiver = (BufferTile) level.getBlockEntity(receiverPos);
            receiver.setConfigurationData(level.registryAccess(), player, buffer.getConfigurationData(level.registryAccess(), player));
            test.assertTrue(receiver.stockBatchMode(0) && receiver.stockTarget(0) == 8 && !receiver.stockReleasing(0) && receiver.stockCount(0) == 0,
                    "MEK configuration copies the settings without copying an active release or stock");
        } finally {
            menu.removed(player);
            player.containerMenu = player.inventoryMenu;
            level.getServer().getPlayerList().remove(player);
        }
        var placed = (BufferTile) BufferIntegrationTest.dismantleAndPlace(test, buffer);
        test.assertTrue(placed.stockBatchMode(0) && placed.stockReleasing(0) && placed.stockCount(0) == 5
                        && placed.stockBatchMode(1) && !placed.stockReleasing(1) && placed.stockCount(1) == 3,
                "Dismantling and placing must move the exact inventory and both ongoing phases once");
        test.succeed();
    }

    @GameTest(template = "phase2", timeoutTicks = 355)
    public static void bothMekanismIntakesStopAtTheirOwnTargetAndReplaceOnlyWhatWasUsed(GameTestHelper test) {
        var buffer = place(test);
        test.assertTrue(buffer.configureStock(0, new ItemStack(Items.IRON_INGOT), 83)
                        && buffer.configureStock(1, new ItemStack(Items.GOLD_INGOT), 29),
                "Both partitions must retain their own quota and item filter");
        var upstreamIron = attachSource(test, buffer, RelativeSide.LEFT);
        upstreamIron.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
        upstreamIron.setItem(1, new ItemStack(Items.IRON_INGOT, 64));
        upstreamIron.setItem(2, new ItemStack(Items.GOLD_INGOT, 12));
        var upstreamGold = attachSource(test, buffer, RelativeSide.RIGHT);
        upstreamGold.setItem(0, new ItemStack(Items.GOLD_INGOT, 64));
        upstreamGold.setItem(1, new ItemStack(Items.IRON_INGOT, 11));
        var markedGold = new ItemStack(Items.GOLD_INGOT, 6);
        markedGold.set(DataComponents.CUSTOM_NAME, Component.literal("Reserved"));
        upstreamGold.setItem(2, markedGold);
        test.runAfterDelay(145, () -> {
            assertStock(test, buffer, upstreamIron, upstreamGold, 45, 35, "initial fill");
            test.runAfterDelay(45, () -> {
                assertStock(test, buffer, upstreamIron, upstreamGold, 45, 35, "while full");
                var level = test.getLevel();
                var front = level.getCapability(Capabilities.ItemHandler.BLOCK, buffer.getBlockPos(),
                        RelativeSide.FRONT.getDirection(buffer.getDirection()));
                var back = level.getCapability(Capabilities.ItemHandler.BLOCK, buffer.getBlockPos(),
                        RelativeSide.BACK.getDirection(buffer.getDirection()));
                var iron = front.extractItem(1, 5, false);
                var gold = back.extractItem(0, 7, false);
                test.assertTrue(ItemStack.matches(iron, new ItemStack(Items.IRON_INGOT, 5))
                                && ItemStack.matches(gold, new ItemStack(Items.GOLD_INGOT, 7))
                                && buffer.stockCount(0) == 78 && buffer.stockCount(1) == 22,
                        "The separate outputs must consume exactly five iron from a secondary slot and seven gold");
                test.runAfterDelay(125, () -> {
                    assertStock(test, buffer, upstreamIron, upstreamGold, 40, 28, "automatic replenishment");
                    test.succeed();
                });
            });
        });
    }

    private static void assertStock(GameTestHelper test, BufferTile buffer, ChestBlockEntity iron, ChestBlockEntity gold,
                                    int remainingIron, int remainingGold, String step) {
        var slots = buffer.getInventorySlots(null);
        test.assertTrue(buffer.stockCount(0) == 83 && buffer.stockCount(1) == 29
                        && slots.subList(0, 4).stream().allMatch(slot -> slot.isEmpty() || slot.getStack().is(Items.IRON_INGOT))
                        && slots.subList(4, 8).stream().allMatch(slot -> slot.isEmpty() || slot.getStack().is(Items.GOLD_INGOT))
                        && iron.countItem(Items.IRON_INGOT) == remainingIron && iron.countItem(Items.GOLD_INGOT) == 12
                        && gold.getItem(0).getCount() == remainingGold && gold.countItem(Items.IRON_INGOT) == 11
                        && gold.getItem(2).getCount() == 6 && gold.getItem(2).has(DataComponents.CUSTOM_NAME),
                "Totals at " + step + " must be exact. Cabinet=" + buffer.stockCount(0) + "/" + buffer.stockCount(1)
                        + ", iron source=" + iron.countItem(Items.IRON_INGOT) + ", gold source=" + gold.getItem(0).getCount());
    }

    @GameTest(template = "phase2")
    @SuppressWarnings("removal")
    public static void menuEditingAndDismantlingPreserveSamplesAndExistingStock(GameTestHelper test) {
        var buffer = place(test);
        var level = test.getLevel();
        var player = test.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        var pos = buffer.getBlockPos();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2);
        var menu = new BufferMenu(1, player.getInventory(), buffer);
        player.containerMenu = menu;
        try {
            var sample = new ItemStack(Items.IRON_INGOT, 11);
            menu.setCarried(sample);
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.sampleButton(0)) && menu.getCarried().getCount() == 11
                            && buffer.stockFilter(0).getCount() == 1 && buffer.stockTarget(0) == 64,
                    "Setting a sample through the authorized menu must use a copy and retain the player's stack");
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.targetButton(0, false, true))
                            && menu.clickMenuButton(player, BufferMenu.targetButton(0, false, true))
                            && buffer.stockTarget(0) == 32 && !menu.clickMenuButton(player, 999),
                    "The vanilla button path must change a valid target, while ignoring invalid commands");
            var side = RelativeSide.LEFT.getDirection(buffer.getDirection());
            var input = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side);
            var rejected = input.insertItem(0, new ItemStack(Items.IRON_INGOT, 60), false);
            test.assertTrue(rejected.getCount() == 28 && buffer.stockCount(0) == 32,
                    "An oversized insert must leave the remaining items in the caller's stack");
            menu.setCarried(new ItemStack(Items.GOLD_INGOT));
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.sampleButton(0)) && buffer.stockFilter(0).is(Items.IRON_INGOT)
                            && menu.getCarried().is(Items.GOLD_INGOT) && buffer.stockCount(0) == 32,
                    "An incompatible existing bay must keep its old filter and stock");
            test.assertTrue(menu.clickMenuButton(player, BufferMenu.targetButton(0, false, true))
                            && buffer.stockTarget(0) == 16 && buffer.stockCount(0) == 32
                            && input.insertItem(0, new ItemStack(Items.IRON_INGOT, 1), false).is(Items.IRON_INGOT),
                    "Lowering the target must keep the existing items and block new insertion until there is room");
            test.assertTrue(buffer.configureStock(1, new ItemStack(Items.GOLD_INGOT), 0), "Zero must be a valid pause target");
            var saved = buffer.saveWithoutMetadata(level.registryAccess());
            var copy = new BufferTile(pos, buffer.getBlockState());
            copy.setLevel(level);
            copy.loadWithComponents(saved, level.registryAccess());
            test.assertTrue(copy.stockFilter(0).is(Items.IRON_INGOT) && copy.stockTarget(0) == 16 && copy.stockCount(0) == 32
                            && copy.stockFilter(1).is(Items.GOLD_INGOT) && copy.stockTarget(1) == 0,
                    "Saving and reloading the actual tile must preserve both independent filters and targets");
            menu.setCarried(ItemStack.EMPTY);
        } finally {
            menu.removed(player);
            player.containerMenu = player.inventoryMenu;
            level.getServer().getPlayerList().remove(player);
        }
        var placed = (BufferTile) BufferIntegrationTest.dismantleAndPlace(test, buffer);
        test.assertTrue(placed.stockFilter(0).is(Items.IRON_INGOT) && placed.stockTarget(0) == 16 && placed.stockCount(0) == 32
                        && placed.stockFilter(1).is(Items.GOLD_INGOT) && placed.stockTarget(1) == 0,
                "The standard cabinet drop must carry both stock rules and the original items exactly once");
        test.succeed();
    }

    private static BufferTile place(GameTestHelper test) {
        test.setBlock(MACHINE, Variant.ITEMS.block());
        return test.getBlockEntity(MACHINE);
    }

    private static ChestBlockEntity attachSource(GameTestHelper test, BufferTile buffer, RelativeSide side) {
        return attachTransporter(test, buffer, side, true);
    }

    private static ChestBlockEntity attachTransporter(GameTestHelper test, BufferTile buffer, RelativeSide side, boolean pull) {
        var level = test.getLevel();
        var facing = side.getDirection(buffer.getDirection());
        var pipePos = buffer.getBlockPos().relative(facing);
        var chestPos = pipePos.relative(facing);
        level.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(pipePos, MekanismBlocks.ADVANCED_LOGISTICAL_TRANSPORTER.get().defaultBlockState());
        if (pull) {
            var tile = (TileEntityLogisticalTransporter) level.getBlockEntity(pipePos);
            tile.getTransmitter().setConnectionTypeRaw(facing, ConnectionType.PULL);
        }
        return (ChestBlockEntity) level.getBlockEntity(chestPos);
    }

    private static IItemHandler port(GameTestHelper test, BufferTile tile, RelativeSide side) {
        return test.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, tile.getBlockPos(), side.getDirection(tile.getDirection()));
    }
}
