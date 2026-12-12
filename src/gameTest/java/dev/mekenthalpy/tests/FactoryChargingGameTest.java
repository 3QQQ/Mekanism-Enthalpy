package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.List;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tier.FactoryTier;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.nearby;
import static dev.mekenthalpy.tests.RedstoneFactoryGameTest.useInstaller;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryChargingGameTest {
    private static final BlockPos FACTORY = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 145)
    public static void chargesFromAnEnergyTabletWithoutOverfillingTheFactory(GameTestHelper test) {
        test.setBlock(FACTORY, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var owner = nearby(test);
        var chargeItem = chargedTablet(3000);
        var menu = (RedstoneFactoryMenu) tile.createMenu(1, owner.getInventory(), owner);
        var playerSlot = menu.slots.stream()
                .filter(slot -> slot.container == owner.getInventory() && slot.getSlotIndex() == 9)
                .findFirst().orElseThrow();
        playerSlot.set(chargeItem);
        test.assertTrue(menu.chargeSlot().mayPlace(chargeItem) && !menu.chargeSlot().mayPlace(new ItemStack(Items.STONE))
                        && !menu.quickMoveStack(owner, playerSlot.index).isEmpty() && playerSlot.getItem().isEmpty(),
                "Shift-click a real energy tablet into the single-item charging slot");
        var buffer = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        int capacity = buffer.getMaxEnergyStored();
        buffer.receiveEnergy(capacity - 120, false);
        tile.controls().setRedstone(2);
        test.runAfterDelay(5, () -> {
            test.assertTrue(tile.energy() == capacity && energy(menu.chargeSlot().getItem()).getEnergyStored() == 2880,
                    "Charge even while processing is paused and take only the available 120 FE");

            var prepared = tile.saveWithoutMetadata();
            prepared.putInt("energy", 0);
            tile.load(prepared);
            tile.controls().setRedstone(0);
            var items = (IItemHandlerModifiable) tile.getCapability(ForgeCapabilities.ITEM_HANDLER)
                    .orElseThrow(IllegalStateException::new);
            items.setStackInSlot(0, new ItemStack(Items.RAW_IRON));
            test.succeedWhen(() -> test.assertTrue(items.getStackInSlot(3).is(Items.IRON_INGOT)
                            && tile.energy() == 880 && energy(tile.chargeInventory().getStackInSlot(0)).getEnergyStored() == 0,
                    "Run a 2000 FE recipe from the remaining charge, conserve the surplus and keep the empty energy tablet"));
        });
    }

    @GameTest(template = "empty", timeoutTicks = 125)
    public static void carriesTheOriginalChargeItemThroughAllTiersAndThePortableDrop(GameTestHelper test) {
        var nativeFurnace = (MachineBlockEntity) CrossSmelterGameTest.place(test, FACTORY, ThermalEndpoints.REDSTONE_FURNACE);
        var cell = chargedTablet(1800);
        nativeFurnace.getSlot(2).setItemStack(cell.copy());
        var owner = nearby(test);
        var installers = List.of(MekanismItems.BASIC_TIER_INSTALLER, MekanismItems.ADVANCED_TIER_INSTALLER,
                MekanismItems.ELITE_TIER_INSTALLER, MekanismItems.ULTIMATE_TIER_INSTALLER);
        for (var installer : installers) {
            owner.setItemInHand(InteractionHand.MAIN_HAND, installer.get().getDefaultInstance());
            test.assertTrue(useInstaller(owner, test.absolutePos(FACTORY)).consumesAction(),
                    "A populated original charge slot can travel with the stock upgrade");
            var upgraded = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
            test.assertTrue(hasOriginalCharge(upgraded, cell), "Keep the exact FE item and its charge on every tier");
        }

        var ultimate = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
        var saved = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, ultimate);
        test.assertTrue(hasOriginalCharge(saved, cell), "Preserve the charge item through chunk serialization");
        var drops = Block.getDrops(ultimate.getBlockState(), test.getLevel(), ultimate.getBlockPos(), ultimate, owner,
                new ItemStack(Items.DIAMOND_PICKAXE));
        test.assertTrue(drops.size() == 1, "The energy tablet travels inside the single portable factory block");
        var targetPos = new BlockPos(2, 1, 0);
        test.setBlock(targetPos, Variant.ULTIMATE.block());
        var target = (RedstoneFactoryTile) test.getBlockEntity(targetPos);
        test.assertTrue(BlockItem.updateCustomBlockEntityTag(test.getLevel(), owner, target.getBlockPos(), drops.get(0))
                        && hasOriginalCharge(target, cell),
                "Placing the dropped block restores the same energy tablet and its original FE");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 75)
    public static void keepsChargeXpAndToolHitboxesDistinctAtTheSmallestTier(GameTestHelper test) {
        var owner = nearby(test);
        for (var kind : Variant.values()) {
            if (kind.tier() != FactoryTier.BASIC) continue;
            test.setBlock(FACTORY, kind.block());
            var tile = (RedstoneFactoryTile) test.getBlockEntity(FACTORY);
            var menu = (RedstoneFactoryMenu) tile.createMenu(1, owner.getInventory(), owner);
            int emptyChargeY = menu.chargeSlot().y;
            int emptyEnergyHeight = menu.energyHeight();
            test.assertTrue(emptyChargeY == menu.xpY() + 1,
                    "Place the charge slot where the XP widget would be when empty: " + kind);

            var saved = tile.saveWithoutMetadata();
            saved.putInt("xp", 8);
            tile.load(saved);
            menu.broadcastChanges();
            int firstPlayerY = menu.slots.stream().filter(slot -> slot.container == owner.getInventory())
                    .mapToInt(slot -> slot.y).min().orElseThrow();
            int chargeTop = menu.chargeSlot().y - 1;
            test.assertTrue(menu.energyHeight() < emptyEnergyHeight
                            && chargeTop >= menu.flameY() + menu.flameHeight() + 2
                            && chargeTop + 18 <= menu.xpY()
                            && menu.xpY() + 16 <= firstPlayerY - 1,
                    "Shorten the energy bar and keep the new slot clear of XP and inventory: " + kind);
            if (menu.catalystSlot() != null) {
                int catalystTop = menu.catalystSlot().y - 1;
                test.assertTrue(catalystTop >= menu.xpY() + 16 && catalystTop + 18 <= firstPlayerY - 1,
                        "Keep the shared tool in its own space: " + kind);
            }
            test.assertTrue(menu.clickMenuButton(owner, 0), "The XP button still claims experience: " + kind);
            menu.broadcastChanges();
            test.assertTrue(menu.chargeSlot().y == emptyChargeY && menu.energyHeight() == emptyEnergyHeight,
                    "Put the charge slot back in the empty XP position: " + kind);
        }
        test.succeed();
    }

    private static boolean hasOriginalCharge(RedstoneFactoryTile tile, ItemStack original) {
        var current = tile.chargeInventory().getStackInSlot(0);
        return ItemStack.isSameItemSameTags(original, current) && energy(current).getEnergyStored() == 1800;
    }

    private static ItemStack chargedTablet(int amount) {
        var stack = new ItemStack(MekanismItems.ENERGY_TABLET.get());
        var energy = energy(stack);
        while (energy.getEnergyStored() < amount) {
            if (energy.receiveEnergy(amount - energy.getEnergyStored(), false) <= 0) {
                throw new IllegalStateException("The native Mekanism energy tablet must be chargeable");
            }
        }
        return stack;
    }

    private static IEnergyStorage energy(ItemStack stack) {
        return stack.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
    }
}

