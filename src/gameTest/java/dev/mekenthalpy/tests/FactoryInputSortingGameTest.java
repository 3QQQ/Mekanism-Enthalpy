package dev.mekenthalpy.tests;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryInputSortingGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 155)
    public static void factorySortingDistributesPipeFeedAndRunsAllNineFurnaces(GameTestHelper test) {
        var factory = place(test, Variant.ULTIMATE);
        var owner = nearby(test);
        var menu = (RedstoneFactoryMenu) factory.createMenu(1, owner.getInventory(), owner);
        var input = factory.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.WEST)
                .orElseThrow(IllegalStateException::new);
        test.assertTrue(!menu.sorting() && input.insertItem(0, new ItemStack(Items.RAW_IRON, 9), false).isEmpty(),
                "Keep existing manual behavior by default and accept the usual pipe input");
        tick(factory);
        test.assertTrue(items(factory).getStackInSlot(0).getCount() == 9 && items(factory).getStackInSlot(8).isEmpty(),
                "An old factory stays manual until sorting is enabled");
        test.assertTrue(menu.clickMenuButton(owner, FactoryControls.SORTING_ON_BUTTON) && menu.sorting(),
                "Enable sorting through the real button handler");
        tick(factory);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
        test.assertTrue(restored.controls().sorting(), "Persist the chosen sorting state");
        var stock = items(restored);
        for (int lane = 0; lane < 9; lane++) {
            test.assertTrue(stock.getStackInSlot(lane).getCount() == 1, "Give each idle lane one complete batch");
        }
        test.getLevel().setBlockEntity(restored);
        restored.controls().setRedstone(0);
        charge(restored, 18_000);
        test.succeedWhen(() -> {
            for (int lane = 0; lane < 9; lane++) {
                test.assertTrue(stock.getStackInSlot(restored.variant().outputStart(lane)).is(Items.IRON_INGOT),
                        "Every sorted lane runs its own recipe");
            }
            test.assertTrue(restored.energy() == 0, "Use the nine individual stock recipe budgets");
        });
    }

    @GameTest(template = "empty", timeoutTicks = 110)
    public static void pressSortingKeepsWholeNineIngotBatches(GameTestHelper test) {
        var factory = place(test, Variant.ADVANCED_PRESSING);
        var stock = items(factory);
        factory.insertCatalyst(item("thermal", "press_packing_3x3_die"), false);
        stock.setStackInSlot(0, new ItemStack(Items.GOLD_INGOT, 29));
        enable(test, factory);
        tick(factory);
        test.assertTrue(stock.getStackInSlot(0).getCount() == 11 && stock.getStackInSlot(1).getCount() == 9
                        && stock.getStackInSlot(2).getCount() == 9 && stock.getStackInSlot(3).isEmpty(),
                "Make three complete nine-ingot batches and preserve the last two ingots");
        factory.controls().setRedstone(0);
        charge(factory, 1200);
        test.succeedWhen(() -> {
            test.assertTrue(factory.energy() == 0 && stock.getStackInSlot(0).getCount() == 2,
                    "Leave exactly the unused remainder");
            for (int lane = 0; lane < 3; lane++) {
                test.assertTrue(stock.getStackInSlot(factory.variant().outputStart(lane)).is(Items.GOLD_BLOCK),
                        "Run each whole press batch");
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void inductionSortingKeepsPaidWorkAndGroupsMaterialsAroundABlockedOutput(GameTestHelper test) {
        var variant = Variant.ADVANCED_INDUCTION;
        var factory = place(test, variant);
        var stock = items(factory);
        int lines = variant.lines();
        var silver = item("thermal", "silver_ingot");
        var original = List.of(new ItemStack(Items.REDSTONE, 4), new ItemStack(Items.COPPER_INGOT, 3), silver.copy());
        var plan = RedstoneFactoryThermal.find(variant, original, ItemStack.EMPTY);
        test.assertTrue(plan != null, "Use the stock signalum recipe");
        factory.acceptTransfer(original, ItemStack.EMPTY, List.of(), 0, 0, null, 0, plan, 200, null);
        var paid = PulverizingFactoryGameTest.work(factory, 0);
        stock.setStackInSlot(1, new ItemStack(Items.REDSTONE, 12));
        stock.setStackInSlot(lines + 2, new ItemStack(Items.COPPER_INGOT, 9));
        stock.setStackInSlot(2 * lines + 2, silver.copyWithCount(3));
        for (int i = 0; i < variant.outputsPerLine(); i++) {
            stock.setStackInSlot(variant.outputStart(3) + i, new ItemStack(Items.COBBLESTONE, 64));
        }
        enable(test, factory);
        tick(factory);
        test.assertTrue(factory.paid(0) == 200 && paid.equals(PulverizingFactoryGameTest.work(factory, 0)),
                "Preserve the paid lane and its exact stored recipe and sample");
        for (int lane : new int[]{0, 1, 2, 4}) {
            test.assertTrue(stock.getStackInSlot(lane).getCount() == 4
                            && stock.getStackInSlot(lines + lane).getCount() == 3
                            && stock.getStackInSlot(2 * lines + lane).getCount() == 1,
                    "Keep all three ingredients together in every usable lane");
        }
        test.assertTrue(stock.getStackInSlot(3).isEmpty() && stock.getStackInSlot(lines + 3).isEmpty()
                        && stock.getStackInSlot(2 * lines + 3).isEmpty(),
                "Skip the empty lane that cannot hold the guaranteed result");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void factorySortingDoesNotMixTaggedItemsAndManualModeStopsFurtherMoves(GameTestHelper test) {
        var factory = place(test, Variant.BASIC);
        var owner = nearby(test);
        var menu = (RedstoneFactoryMenu) factory.createMenu(1, owner.getInventory(), owner);
        var stock = items(factory);
        var labeled = new ItemStack(Items.RAW_IRON, 6);
        labeled.setHoverName(Component.literal("QA"));
        stock.setStackInSlot(0, labeled);
        stock.setStackInSlot(1, new ItemStack(Items.RAW_IRON, 3));
        test.assertTrue(menu.clickMenuButton(owner, FactoryControls.SORTING_ON_BUTTON), "Enable sorting");
        tick(factory);
        test.assertTrue(stock.getStackInSlot(0).getCount() == 3 && stock.getStackInSlot(0).hasCustomHoverName()
                        && stock.getStackInSlot(2).getCount() == 3 && stock.getStackInSlot(2).hasCustomHoverName()
                        && stock.getStackInSlot(1).getCount() == 3 && !stock.getStackInSlot(1).hasCustomHoverName(),
                "Group stackable inputs by their item and their NBT");
        test.assertTrue(menu.clickMenuButton(owner, FactoryControls.SORTING_OFF_BUTTON) && !menu.sorting(),
                "Switch back to manual operation through the same menu");
        stock.setStackInSlot(2, ItemStack.EMPTY);
        stock.setStackInSlot(0, labeled.copyWithCount(6));
        tick(factory);
        test.assertTrue(stock.getStackInSlot(0).getCount() == 6 && stock.getStackInSlot(2).isEmpty(),
                "Manual mode leaves subsequent input alone");
        test.succeed();
    }

    private static RedstoneFactoryTile place(GameTestHelper test, Variant variant) {
        test.setBlock(FACTORY, variant.block());
        var factory = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        factory.controls().setRedstone(2);
        MachineParts.get(factory).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        return factory;
    }

    private static void enable(GameTestHelper test, RedstoneFactoryTile tile) {
        test.assertTrue(tile.changeControls(nearby(test), FactoryControls.SORTING_ON_BUTTON), "Enable input sorting");
    }

    private static IItemHandlerModifiable items(RedstoneFactoryTile factory) {
        return (IItemHandlerModifiable) factory.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
    }

    private static void charge(RedstoneFactoryTile factory, int amount) {
        factory.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(amount, false);
    }

    private static void tick(RedstoneFactoryTile factory) {
        RedstoneFactoryTile.tick(factory.getLevel(), factory.getBlockPos(), factory.getBlockState(), factory);
    }

    private static ItemStack item(String namespace, String name) {
        return CrossSmelterGameTest.part(new ResourceLocation(namespace, name));
    }
}

