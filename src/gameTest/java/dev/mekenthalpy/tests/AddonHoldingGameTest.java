package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.HoldingSupport;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import static dev.mekenthalpy.tests.HoldingGameTest.enchant;
import static dev.mekenthalpy.tests.HoldingGameTest.item;

/** Use the installed Forge addons' actual handlers without making their API jars mandatory for ordinary builds. */
@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AddonHoldingGameTest {
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void ae2HoldingChangesBytesAndRealNetworkInsertionButNotTypeCost(GameTestHelper test) throws Exception {
        if (!ModList.get().isLoaded("ae2")) {
            test.succeed();
            return;
        }
        int count = 0;
        for (String id : List.of("ae2:item_storage_cell_1k", "ae2:fluid_storage_cell_1k", "appmek:chemical_storage_cell_1k",
                "megacells:item_storage_cell_1m", "megacells:fluid_storage_cell_1m", "megacells:chemical_storage_cell_1m", "ae2things:disk_drive_1k")) {
            if (!ForgeRegistries.ITEMS.containsKey(ResourceLocation.parse(id))) {
                continue;
            }
            var plain = item(id);
            var held = enchant(test, plain, 4);
            var bytes = held.getItem().getClass().getMethod("getBytes", ItemStack.class);
            int base = (int) bytes.invoke(plain.getItem(), plain);
            int expanded = (int) bytes.invoke(held.getItem(), held);
            test.assertTrue(base > 0 && expanded == base * 3, "Increase bytes on " + id + " " + base + " / " + expanded);
            if (id.equals("ae2:item_storage_cell_1k")) {
                var cells = Class.forName("appeng.api.storage.StorageCells");
                var inventory = cells.getMethod("getCellInventory", ItemStack.class, Class.forName("appeng.api.storage.cells.ISaveProvider"));
                Object normal = inventory.invoke(null, plain, null);
                Object extended = inventory.invoke(null, held, null);
                Class<?> key = Class.forName("appeng.api.stacks.AEItemKey");
                Object iron = key.getMethod("of", ItemStack.class).invoke(null, new ItemStack(Items.IRON_INGOT));
                var action = Class.forName("appeng.api.config.Actionable");
                var source = Class.forName("appeng.api.networking.security.IActionSource");
                var insert = Class.forName("appeng.api.storage.MEStorage").getMethod("insert",
                        Class.forName("appeng.api.stacks.AEKey"), long.class, action, source);
                var context = source.getMethod("empty").invoke(null);
                var execute = action.getField("MODULATE").get(null);
                long vanilla = (long) insert.invoke(normal, iron, 1_000_000L, execute, context);
                long actual = (long) insert.invoke(extended, iron, 1_000_000L, execute, context);
                test.assertTrue(vanilla > 0 && actual - vanilla == (expanded - base) * 8L,
                        "Real item limit retains the original type overhead " + vanilla + " / " + actual);
                test.assertTrue(dev.mekenthalpy.integration.thermal.HoldingRemoval.overCapacity(held), "Disallow removal on a full AE2 cell");
                System.out.println("MKE_AE2_INSERT_OK normal=" + vanilla + " expanded=" + actual);
            }
            count++;
        }
        test.assertTrue(count >= 2, "Exercise at least the two AE2 base cell families");
        System.out.println("MKE_AE2_HOLDING_OK examples=" + count);
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void sophisticatedBackpackStacksHoldingAndNativeStackUpgrades(GameTestHelper test) throws Exception {
        if (ModList.get().isLoaded("sophisticatedbackpacks")) {
            var backpack = enchant(test, item("sophisticatedbackpacks:iron_backpack"), 4);
            var capability = (Capability<?>) Class.forName("net.p3pp3rf1y.sophisticatedbackpacks.api.CapabilityBackpackWrapper")
                    .getMethod("getCapabilityInstance").invoke(null);
            Object wrapper = backpack.getCapability(capability).orElseThrow(AssertionError::new);
            var inventory = handler(wrapper, "getInventoryHandler");
            test.assertTrue(inventory.getSlotLimit(0) == 192, "Expanded backpack slot limit " + inventory.getSlotLimit(0));
            var upgrades = handler(wrapper, "getUpgradeHandler");
            var result = upgrades.insertItem(0, item("sophisticatedbackpacks:stack_upgrade_tier_1"), false);
            int enlarged = inventory.getSlotLimit(0);
            test.assertTrue(result.isEmpty() && enlarged > 192, "Combine Holding with an ordinary stack upgrade " + enlarged);
            for (int index = 0; index < 4; index++) {
                test.assertTrue(inventory.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(), "Use real enlarged inventory");
            }
            test.assertTrue(inventory.getStackInSlot(0).getCount() == 256, "Four stacks in one slot");
            test.assertTrue(dev.mekenthalpy.integration.thermal.HoldingRemoval.overCapacity(backpack), "Disallow removal on an overloaded backpack");
            System.out.println("MKE_BACKPACK_HOLDING_OK base=64 holding=192 stack_upgrade=" + enlarged);
        }
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void sophisticatedPlacedStorageRetainsHoldingWhenReloadedAndBroken(GameTestHelper test) throws Exception {
        if (!ModList.get().isLoaded("sophisticatedstorage")) {
            test.succeed();
            return;
        }
        var level = test.getLevel();
        var pos = test.absolutePos(new BlockPos(1, 1, 1));
        for (String name : List.of("barrel", "chest", "shulker_box", "limited_barrel_1")) {
            var base = item("sophisticatedstorage:" + name);
            int plain = storage(place(test, pos, base.copy())).getSlotLimit(0);
            var tile = place(test, pos, enchant(test, base, 2));
            var inventory = storage(tile);
            Object actual = Class.forName("net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity")
                    .getMethod("getStorageWrapper").invoke(tile);
            int observed = actual instanceof HoldingSupport.Slots slots ? slots.mekenthalpy$slotHolding() : -1;
            int calculated = (int) Class.forName("net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem")
                    .getMethod("getInventorySlotLimit", Class.forName("net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper")).invoke(null, actual);
            test.assertTrue(HoldingSupport.level(tile) == 2 && inventory.getSlotLimit(0) == plain * 2,
                    "Scale placed " + name + ", base " + plain + ", actual " + inventory.getSlotLimit(0) + " level " + HoldingSupport.level(tile)
                            + " wrapper " + observed + " calculated " + calculated);
            for (int index = 0; index < 2; index++) {
                test.assertTrue(inventory.insertItem(0, new ItemStack(Items.STONE, 64), false).isEmpty(), "Use additional slots in " + name);
            }
            var restored = CrossSmelterGameTest.readRegion(test, tile);
            level.setBlockEntity(restored);
            var readback = storage(restored);
            test.assertTrue(HoldingSupport.level(restored) == 2 && readback.getSlotLimit(0) == plain * 2 && readback.getStackInSlot(0).getCount() == 128,
                    "Region re-read preserves capacity and contents in " + name);
            var drops = Block.getDrops(restored.getBlockState(), level, pos, restored, RedstoneFactoryGameTest.nearby(test),
                    new ItemStack(Items.DIAMOND_PICKAXE));
            var carried = drops.stream().filter(stack -> stack.is(base.getItem())).findFirst().orElseThrow();
            test.assertTrue(HoldingSupport.level(carried) == 2, "Return the enchantment with " + name);
            System.out.println("MKE_SOPH_STORAGE_OK block=" + name + " base=" + plain + " enchanted=" + readback.getSlotLimit(0));
        }
        test.succeed();
    }

    private static BlockEntity place(GameTestHelper test, BlockPos pos, ItemStack stack) {
        var level = test.getLevel();
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var context = new DirectionalPlaceContext(level, pos, Direction.UP, stack, Direction.UP);
        test.assertTrue(((BlockItem) stack.getItem()).place(context).consumesAction(), "Place Sophisticated Storage");
        return level.getBlockEntity(pos);
    }

    private static IItemHandler storage(BlockEntity block) throws Exception {
        var type = Class.forName("net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity");
        return handler(type.getMethod("getStorageWrapper").invoke(block), "getInventoryHandler");
    }

    private static IItemHandler handler(Object wrapper, String method) throws Exception {
        return (IItemHandler) Class.forName("net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper").getMethod(method).invoke(wrapper);
    }
}
