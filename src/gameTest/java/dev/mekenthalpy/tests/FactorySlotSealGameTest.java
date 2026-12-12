package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactorySlotSealGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 110)
    public static void sealsSkipAutomationAndSortingUntilPickedUpManually(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var owner = nearby(test);
        var menu = (RedstoneFactoryMenu) tile.createMenu(1, owner.getInventory(), owner);
        var stock = inventory(tile);
        var seal = seal("Manual feed seal");
        var ore = new ItemStack(Items.RAW_IRON, 6);
        stock.setStackInSlot(0, ore.copy());

        menu.setCarried(seal.copy());
        menu.clicked(0, 0, ClickType.PICKUP, owner);
        test.assertTrue(ItemStack.matches(menu.getCarried(), seal) && ItemStack.matches(stock.getStackInSlot(0), ore),
                "A carried seal cannot replace feed already in the slot");
        menu.clicked(1, 0, ClickType.PICKUP, owner);
        test.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(stock.getStackInSlot(1), seal),
                "Install exactly one seal in an empty feed slot");

        var sided = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        test.assertTrue(sided.extractItem(1, 64, false).isEmpty() && stock.extractItem(1, 64, false).isEmpty()
                        && ItemStack.matches(sided.insertItem(1, ore.copy(), false), ore)
                        && ItemStack.matches(sided.insertItem(2, seal.copy(), false), seal),
                "Item ports cannot remove the seal, insert into the sealed slot, or deploy another seal");
        tile.controls().setRedstone(2);
        test.assertTrue(menu.clickMenuButton(owner, FactoryControls.SORTING_ON_BUTTON), "Enable the factory sorter");
        tick(tile);
        test.assertTrue(stock.getStackInSlot(0).getCount() == 3 && stock.getStackInSlot(2).getCount() == 3
                        && ItemStack.matches(stock.getStackInSlot(1), seal),
                "Only the two open lines share the feed");
        menu.clicked(1, 0, ClickType.PICKUP, owner);
        test.assertTrue(ItemStack.matches(menu.getCarried(), seal) && stock.getStackInSlot(1).isEmpty(),
                "Take the actual seal back using the player cursor");
        tick(tile);
        test.assertTrue(stock.getStackInSlot(0).getCount() == 2 && stock.getStackInSlot(1).getCount() == 2
                        && stock.getStackInSlot(2).getCount() == 2,
                "The reopened line participates in the next sorting pass");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void nativeInductionKeepsFeedAndCatalystSealsThroughTiersAndLoot(GameTestHelper test) {
        var source = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.INDUCTION_SMELTER);
        var inputSeal = seal("Native third feed");
        var catalystSeal = seal("Native catalyst");
        source.getSlot(2).setItemStack(inputSeal.copy());
        source.getSlot(3).setItemStack(catalystSeal.copy());
        var owner = nearby(test);
        var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
        for (var installer : installers) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
            test.assertTrue(useInstaller(owner, test.absolutePos(FACTORY)).consumesAction(),
                    "The tier installer accepts occupied seal positions");
            assertSeals(test, (RedstoneFactoryTile) test.getBlockEntity(FACTORY), inputSeal, catalystSeal);
        }
        var ultimate = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var restored = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, ultimate);
        assertSeals(test, restored, inputSeal, catalystSeal);

        var drop = Block.getDrops(ultimate.getBlockState(), test.getLevel(), ultimate.getBlockPos(), ultimate, owner,
                new ItemStack(Items.DIAMOND_PICKAXE));
        test.assertTrue(drop.size() == 1, "Both seals stay with the single factory block");
        var placeAt = new BlockPos(2, 1, 0);
        test.setBlock(placeAt, Variant.ULTIMATE_INDUCTION.block());
        var placed = (RedstoneFactoryTile) test.getBlockEntity(placeAt);
        test.assertTrue(BlockItem.updateCustomBlockEntityTag(test.getLevel(), owner, placed.getBlockPos(), drop.get(0)),
                "Restore the portable factory inventory");
        assertSeals(test, placed, inputSeal, catalystSeal);
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 150)
    public static void sealedSharedMoldAllowsTheUnmoldedChillerRecipe(GameTestHelper test) {
        var variant = Variant.BASIC_CHILLING;
        test.setBlock(FACTORY, variant.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var owner = nearby(test);
        var menu = (RedstoneFactoryMenu) tile.createMenu(1, owner.getInventory(), owner);
        var seal = seal("Shared mold seal");
        menu.setCarried(seal.copy());
        menu.clicked(menu.catalystSlot().index, 0, ClickType.PICKUP, owner);
        test.assertTrue(menu.getCarried().isEmpty() && ItemStack.matches(tile.catalystDisplay(), seal),
                "Place the native seal in the shared mold slot");
        var port = tile.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        test.assertTrue(port.extractItem(0, 1, false).isEmpty(), "A pipe cannot lift the shared mold seal");

        tile.receiveOriginalFluids(List.of(new FluidStack(Fluids.WATER, 1000)));
        MachineParts.get(tile).install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new).receiveEnergy(2000, false);
        test.succeedWhen(() -> {
            test.assertTrue(tile.energy() == 0 && tile.fluidStorage().contents().get(0).fluid().isEmpty()
                            && inventory(tile).getStackInSlot(variant.outputStart(0)).is(Items.ICE),
                    "The block makes ice with the native unmolded recipe and leaves the seal intact");
            menu.clicked(menu.catalystSlot().index, 0, ClickType.PICKUP, owner);
            test.assertTrue(ItemStack.matches(menu.getCarried(), seal) && tile.catalystDisplay().isEmpty(),
                    "The player can retrieve the shared seal directly");
        });
    }

    private static void assertSeals(GameTestHelper test, RedstoneFactoryTile factory, ItemStack input, ItemStack catalyst) {
        var stock = inventory(factory);
        int slot = 2 * factory.variant().lines();
        int shared = factory.variant().feedSlots();
        test.assertTrue(ItemStack.matches(stock.getStackInSlot(slot), input)
                        && ItemStack.matches(stock.getStackInSlot(shared), catalyst),
                "Keep the exact seals in the third row and the shared catalyst slot");
        test.assertTrue(stock.extractItem(slot, 64, true).isEmpty() && stock.extractItem(shared, 64, true).isEmpty(),
                "Keep seals protected from item extraction after each restore");
    }

    private static IItemHandlerModifiable inventory(RedstoneFactoryTile tile) {
        return (IItemHandlerModifiable) tile.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
    }

    private static void tick(RedstoneFactoryTile tile) {
        RedstoneFactoryTile.tick(tile.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }

    private static ItemStack seal(String name) {
        return CrossSmelterGameTest.part(new ResourceLocation("thermal", "slot_seal")).setHoverName(Component.literal(name));
    }
}

