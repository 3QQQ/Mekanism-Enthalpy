package dev.mekenthalpy.tests;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.api.storage.cells.IBasicCellItem;
import appeng.blockentity.storage.DriveBlockEntity;
import appeng.me.cells.BasicCellInventory;
import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

@GameTestHolder("mekenthalpyholdingqa")
@PrefixGameTestTemplate(false)
public final class Ae2CellHoldingTest {
    private static final Logger LOG = LogUtils.getLogger();
    private static final IActionSource ACTION = IActionSource.empty();
    private static final BlockPos DRIVE = new BlockPos(1, 1, 1);
    private static final BlockPos MENU = new BlockPos(1, 1, 3);

    @GameTest(template = "phase2", batch = "ae2HoldingCells")
    public static void allStockTiersUseFourHoldingLevelsAndKeepNativeTypeCosts(GameTestHelper test) {
        var holding = HoldingTest.enchantment(test);
        for (String medium : List.of("item", "fluid")) {
            for (int tier : new int[]{1, 4, 16, 64, 256}) {
                var stack = cell(medium + "_storage_cell_" + tier + "k");
                var item = (IBasicCellItem) stack.getItem();
                int types = item.getTotalTypes(stack);
                int perType = item.getBytesPerType(stack);
                test.assertTrue(holding.value().canEnchant(stack) && stack.isEnchantable() && item.getBytes(stack) == tier * 1_024,
                        "The unenchanted cell must keep its native byte count and accept Holding");
                for (int enchantmentLevel = 1; enchantmentLevel <= 4; enchantmentLevel++) {
                    var enchanted = stack.copy();
                    enchanted.enchant(holding, enchantmentLevel);
                    var loaded = InnovationEquipmentTest.reload(test, enchanted);
                    test.assertTrue(inventory(loaded).getTotalBytes() == tier * 512L * (2 + enchantmentLevel)
                                    && item.getTotalTypes(loaded) == types && item.getBytesPerType(loaded) == perType,
                            "Wrong bytes or changed type rules for " + medium + " " + tier + "k Holding " + enchantmentLevel);
                }
            }
        }
        test.assertTrue(!holding.value().canEnchant(cell("creative_storage_cell")) && !holding.value().canEnchant(cell("spatial_storage_cell_2")),
                "Creative and spatial disks must retain their native rules");

        var high = cell("fluid_storage_cell_256k");
        high.enchant(holding, 4);
        var storage = inventory(high);
        var water = AEFluidKey.of(Fluids.WATER);
        long expected = oneTypeCapacity(high, water);
        test.assertTrue(expected > Integer.MAX_VALUE && storage.insert(water, expected + 1, Actionable.MODULATE, ACTION) == expected,
                "A full 256k Holding IV fluid storage cell must accept amounts beyond the signed integer range");
        storage.persist();
        var loaded = inventory(InnovationEquipmentTest.reload(test, high));
        test.assertTrue(loaded.getAvailableStacks().get(water) == expected && loaded.extract(water, expected, Actionable.MODULATE, ACTION) == expected,
                "Serializing and extracting a full high-tier fluid cell must retain the exact long quantity");
        LOG.info("MKE_AE2_HOLDING_TIERS_OK 10 stock cells, levels 1–4, 256k fluid count={} mB", expected);
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "ae2HoldingCells")
    public static void nativeEnchantingAndCellUpgradeRetainTheEffectAndStoredItems(GameTestHelper test) {
        var level = test.getLevel();
        var holding = HoldingTest.enchantment(test);
        var player = FakePlayerFactory.getMinecraft(level);
        player.giveExperienceLevels(40);
        test.setBlock(MENU, Blocks.ENCHANTING_TABLE);
        var enchanting = new EnchantmentMenu(41, player.getInventory(),
                ContainerLevelAccess.create(level, test.absolutePos(MENU)));
        player.containerMenu = enchanting;
        enchanting.getSlot(0).set(cell("item_storage_cell_1k"));
        enchanting.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
        int offer = -1;
        for (int slot = 0; slot < enchanting.costs.length; slot++) {
            if (enchanting.levelClue[slot] > 0 && enchanting.costs[slot] > 0 && enchanting.enchantClue[slot] >= 0) {
                offer = slot;
                if (enchanting.clickMenuButton(player, offer)) {
                    break;
                }
            }
        }
        test.assertTrue(offer >= 0 && EnchantmentHelper.getItemEnchantmentLevel(holding, enchanting.getSlot(0).getItem()) > 0,
                "The real enchanting table must apply Holding to an ordinary AE2 disk");
        player.closeContainer();

        var disk = NativeStorageHoldingTest.anvil(test, player, holding, cell("item_storage_cell_1k"));
        var contents = inventory(disk);
        var cobble = AEItemKey.of(Items.COBBLESTONE);
        test.assertTrue(contents.getTotalBytes() == 3072 && contents.insert(cobble, 20_000, Actionable.MODULATE, ACTION) == 20_000,
                "Using a Holding book and a 1k disk must enable 20,000 actual items");
        contents.persist();
        var recipe = level.getRecipeManager().byKey(id("ae2:upgrade/item_storage_cell_1k_to_4k")).orElseThrow().value();
        var input = CraftingInput.of(2, 1, List.of(disk, cell("cell_component_4k")));
        var upgrade = (appeng.recipes.game.StorageCellUpgradeRecipe) recipe;
        test.assertTrue(upgrade.matches(input, level), "AE2's real upgrade recipe must accept a populated enchanted cell");
        var upgraded = upgrade.assemble(input, level.registryAccess());
        test.assertTrue(upgraded.is(cell("item_storage_cell_4k").getItem())
                        && EnchantmentHelper.getItemEnchantmentLevel(holding, upgraded) == 4
                        && inventory(upgraded).getTotalBytes() == 12_288
                        && inventory(upgraded).getAvailableStacks().get(cobble) == 20_000,
                "The original AE2 cell upgrade must keep Holding and all stored items");
        LOG.info("MKE_AE2_HOLDING_UPGRADE_OK enchantment table, anvil, 20,000 stored, 4k Holding IV = 12,288 bytes");
        test.succeed();
    }

    @GameTest(template = "phase2", batch = "ae2HoldingDrive", timeoutTicks = 240)
    public static void poweredDriveKeepsItemAndFluidContentsWhenCellsShrink(GameTestHelper test) {
        var holding = HoldingTest.enchantment(test);
        var itemCell = cell("item_storage_cell_1k");
        var fluidCell = cell("fluid_storage_cell_1k");
        itemCell.enchant(holding, 4);
        fluidCell.enchant(holding, 4);
        test.setBlock(DRIVE, block("drive"));
        test.setBlock(DRIVE.east(), block("creative_energy_cell"));
        DriveBlockEntity drive = test.getBlockEntity(DRIVE);
        drive.getInternalInventory().setItemDirect(0, itemCell);
        drive.getInternalInventory().setItemDirect(1, fluidCell);
        var cobble = AEItemKey.of(Items.COBBLESTONE);
        var water = AEFluidKey.of(Fluids.WATER);
        long items = oneTypeCapacity(itemCell, cobble);
        long fluid = oneTypeCapacity(fluidCell, water);
        test.startSequence().thenWaitUntil(() -> test.assertTrue(drive.getMainNode().isActive()
                        && drive.getOriginalCellInventory(0) != null && drive.getOriginalCellInventory(1) != null,
                "Wait for a powered AE2 drive to mount both cells")).thenExecute(() -> {
            var storage = network(drive);
            test.assertTrue(storage.insert(cobble, items + 1, Actionable.SIMULATE, ACTION) == items
                            && storage.insert(water, fluid + 1, Actionable.SIMULATE, ACTION) == fluid
                            && storage.getAvailableStacks().get(cobble) == 0 && storage.getAvailableStacks().get(water) == 0,
                    "The powered AE2 grid's simulated input must use enhanced bytes without depositing anything");
            test.assertTrue(storage.insert(cobble, items + 1, Actionable.MODULATE, ACTION) == items
                            && storage.insert(water, fluid + 1, Actionable.MODULATE, ACTION) == fluid,
                    "The real drive must accept precisely the expanded capacity");

            var player = FakePlayerFactory.getMinecraft(test.getLevel());
            var itemsOff = disenchant(test, player, detach(drive, 0));
            var fluidsOff = disenchant(test, player, detach(drive, 1));
            itemsOff = InnovationEquipmentTest.reload(test, itemsOff);
            fluidsOff = InnovationEquipmentTest.reload(test, fluidsOff);
            test.assertTrue(inventory(itemsOff).getTotalBytes() == 1024 && inventory(fluidsOff).getTotalBytes() == 1024
                            && inventory(itemsOff).getAvailableStacks().get(cobble) == items
                            && inventory(fluidsOff).getAvailableStacks().get(water) == fluid,
                    "Vanilla grindstone and disk readback must retain every item and mB when capacity decreases");
            drive.getInternalInventory().setItemDirect(0, itemsOff);
            drive.getInternalInventory().setItemDirect(1, fluidsOff);
        }).thenWaitUntil(() -> test.assertTrue(network(drive).getAvailableStacks().get(cobble) == items
                        && network(drive).getAvailableStacks().get(water) == fluid,
                "Read back exact stored amounts through the real drive")).thenExecute(() -> {
            var storage = network(drive);
            long originalItems = oneTypeCapacity(cell("item_storage_cell_1k"), cobble);
            long originalFluid = oneTypeCapacity(cell("fluid_storage_cell_1k"), water);
            test.assertTrue(storage.insert(cobble, 1, Actionable.MODULATE, ACTION) == 0
                            && storage.insert(water, 1, Actionable.MODULATE, ACTION) == 0,
                    "Default over-capacity cells must decline additional input");
            test.assertTrue(storage.extract(cobble, items - originalItems + 64, Actionable.MODULATE, ACTION) == items - originalItems + 64
                            && storage.extract(water, fluid - originalFluid + 1000, Actionable.MODULATE, ACTION) == fluid - originalFluid + 1000,
                    "All overflow must remain extractable through the grid");
            test.assertTrue(storage.insert(cobble, 65, Actionable.MODULATE, ACTION) == 64
                            && storage.insert(water, 1001, Actionable.MODULATE, ACTION) == 1000,
                    "After draining below capacity, insertion must resume and stop at the unenchanted capacity");
            LOG.info("MKE_AE2_HOLDING_DRIVE_OK items={} -> {} and fluids={} -> {} mB, overflow drain and safe remaining amounts",
                    originalItems, items, originalFluid, fluid);
        }).thenSucceed();
    }

    private static ItemStack disenchant(GameTestHelper test, net.minecraft.server.level.ServerPlayer player, ItemStack disk) {
        test.setBlock(MENU, Blocks.GRINDSTONE);
        var menu = new GrindstoneMenu(46, player.getInventory(), ContainerLevelAccess.create(test.getLevel(), test.absolutePos(MENU)));
        player.containerMenu = menu;
        menu.getSlot(0).set(disk);
        var result = menu.getSlot(2).safeTake(1, 1, player);
        test.assertTrue(!result.isEmpty() && !result.isEnchanted(), "The real grindstone must allow taking the downgraded cell");
        player.closeContainer();
        return result;
    }

    private static ItemStack detach(DriveBlockEntity drive, int slot) {
        var cell = drive.getOriginalCellInventory(slot);
        cell.persist();
        var physicalInventory = drive.getInternalInventory();
        var stack = physicalInventory.getStackInSlot(slot);
        physicalInventory.setItemDirect(slot, ItemStack.EMPTY);
        return stack;
    }

    private static MEStorage network(DriveBlockEntity drive) {
        return drive.getMainNode().getGrid().getStorageService().getInventory();
    }

    private static long oneTypeCapacity(ItemStack disk, AEKey key) {
        var inventory = inventory(disk);
        return (inventory.getTotalBytes() - inventory.getBytesPerType()) * key.getType().getAmountPerByte();
    }

    private static BasicCellInventory inventory(ItemStack disk) {
        return (BasicCellInventory) StorageCells.getCellInventory(disk, null);
    }

    private static net.minecraft.world.level.block.Block block(String path) {
        return BuiltInRegistries.BLOCK.getOptional(id("ae2:" + path)).orElseThrow();
    }

    private static ItemStack cell(String path) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id("ae2:" + path)).orElseThrow());
    }

    private static ResourceLocation id(String value) {
        return ResourceLocation.parse(value);
    }
}
