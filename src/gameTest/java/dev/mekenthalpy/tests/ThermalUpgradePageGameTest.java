package dev.mekenthalpy.tests;

import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import dev.mekenthalpy.menu.ThermalUpgradeMenu.State;
import mekanism.api.Upgrade;
import mekanism.common.inventory.slot.UpgradeInventorySlot;
import mekanism.common.registries.MekanismItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Enthalpy.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThermalUpgradePageGameTest {
    private static final BlockPos POS = new BlockPos(0, 1, 0);

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void twoViewersShareSlotsAndInstallOnce(GameTestHelper test) {
        test.setBlock(POS, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var player = RedstoneFactoryGameTest.nearby(test);
        var visitor = RedstoneFactoryGameTest.nearby(test);
        var first = (RedstoneFactoryMenu) tile.createMenu(8, player.getInventory(), player);
        var second = (RedstoneFactoryMenu) tile.createMenu(9, visitor.getInventory(), visitor);
        var page = first.thermalUpgrades();
        var other = second.thermalUpgrades();
        test.assertTrue(page.host() == other.host() && page.input() != other.input()
                        && page.input().getInventorySlot() instanceof UpgradeInventorySlot
                        && page.output().getInventorySlot() instanceof UpgradeInventorySlot
                        && page.host().getComponent().getSupportedTypes().size() == 3,
                "Each viewer has virtual slots on the same native MEK component");
        test.assertTrue(first.clickMenuButton(player, State.OPEN) && !other.open(), "Opening a page is per viewer");
        var speed = new ItemStack(MekanismItems.SPEED_UPGRADE.get(), Upgrade.SPEED.getMax() + 1);
        first.setCarried(speed);
        first.clicked(page.input().index, 0, ClickType.PICKUP, player);
        test.assertTrue(first.getCarried().isEmpty() && page.input().getItem().getCount() == 9
                        && !other.input().mayPickup(visitor) && !second.clickMenuButton(visitor, State.REMOVE),
                "A closed page cannot extract items or issue a removal");
        test.assertTrue(second.clickMenuButton(visitor, State.OPEN) && first.clickMenuButton(player, State.CLOSE),
                "Closing one menu leaves the other open");
        test.runAfterDelay(10, () -> {
            test.assertTrue(other.installed(0) == 0 && other.progress() > 0 && other.progress() < 1000,
                    "The component advances once per machine tick even with two viewers");
        });
        test.runAfterDelay(24, () -> {
            test.assertTrue(page.installed(0) == 8 && other.installed(0) == 8 && page.input().getItem().getCount() == 1,
                    "Apply the native limit once and retain overflow");
            second.clicked(other.input().index, 0, ClickType.PICKUP, visitor);
            test.assertTrue(second.getCarried().getCount() == 1 && page.input().getItem().isEmpty(), "Return overflow exactly once");
            test.assertTrue(!first.clickMenuButton(player, State.REMOVE) && second.clickMenuButton(visitor, State.REMOVE)
                    && page.installed(0) == 7 && page.output().getItem().getCount() == 1, "Uninstall one to the shared return slot");
            first.clickMenuButton(player, State.OPEN);
            test.assertTrue(first.clickMenuButton(player, State.REMOVE + 1) && other.installed(0) == 0
                            && other.output().getItem().getCount() == 8 && !second.clickMenuButton(visitor, State.REMOVE + 1),
                    "Batch removal updates both menus and cannot return the same stack twice");
            first.clicked(page.output().index, 0, ClickType.PICKUP, player);
            test.assertTrue(first.getCarried().getCount() == 8 && !other.output().hasItem(),
                    "Only the first viewer receives the stack");
            System.out.println("MKE_NATIVE_UPGRADES_SHARED_OK two viewers, timer, max, overflow, single and batch removal");
            test.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void fullReturnAndEnergyLimitsProtectInstalledUpgrades(GameTestHelper test) {
        test.setBlock(POS, Variant.BASIC.block());
        var tile = (RedstoneFactoryTile) test.getBlockEntity(POS);
        var player = RedstoneFactoryGameTest.nearby(test);
        var parts = MachineParts.get(tile);
        var menu = (RedstoneFactoryMenu) tile.createMenu(21, player.getInventory(), player);
        var page = menu.thermalUpgrades();
        menu.clickMenuButton(player, State.OPEN);
        parts.install(0, new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 8));
        parts.install(1, new ItemStack(MekanismItems.ENERGY_UPGRADE.get(), 8));
        parts.install(2, new ItemStack(MekanismItems.MUFFLING_UPGRADE.get(), Upgrade.MUFFLING.getMax()));
        var returned = new ItemStack(MekanismItems.SPEED_UPGRADE.get());
        int maximum = returned.getMaxStackSize();
        page.output().set(returned.copyWithCount(maximum));
        test.assertTrue(!menu.clickMenuButton(player, State.REMOVE + 1) && page.installed(0) == 8
                        && !menu.clickMenuButton(player, State.REMOVE + 4), "A full or incompatible return slot blocks removal");
        page.output().set(returned.copyWithCount(maximum - 2));
        test.assertTrue(menu.clickMenuButton(player, State.REMOVE + 1) && page.installed(0) == 6
                        && page.output().getItem().getCount() == maximum, "Batch removal fills only the remaining space");
        page.output().set(ItemStack.EMPTY);
        var energy = tile.getCapability(ForgeCapabilities.ENERGY).orElseThrow(IllegalStateException::new);
        int stored = tile.variant().capacity() + 1;
        test.assertTrue(energy.receiveEnergy(stored, false) == stored && !menu.clickMenuButton(player, State.REMOVE + 3)
                        && page.installed(1) == 8 && !page.output().hasItem(), "Prevent reduced capacity from discarding FE");
        test.assertTrue(menu.clickMenuButton(player, State.REMOVE + 5) && page.installed(2) == 0 && !parts.isMuffled()
                        && page.output().getItem().getCount() == Upgrade.MUFFLING.getMax(), "Use the native muffling maximum");
        System.out.println("MKE_NATIVE_UPGRADES_GUARDS_OK full and partial returns, mismatches and stored FE");
        test.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void queuedUpgradeSurvivesLegacyDataAndTierChange(GameTestHelper test) {
        var machine = (MachineBlockEntity) CrossSmelterGameTest.place(test, POS, ThermalEndpoints.REDSTONE_FURNACE);
        var parts = MachineParts.get(machine);
        var player = RedstoneFactoryGameTest.nearby(test);
        var menu = machine.createMenu(43, player.getInventory(), player);
        var page = ((ThermalUpgradeMenu) menu).thermalUpgrades();
        menu.clickMenuButton(player, State.OPEN);
        test.assertTrue(page.supported() == 1 && !page.input().mayPlace(new ItemStack(MekanismItems.ENERGY_UPGRADE.get()))
                        && !page.input().mayPlace(new ItemStack(MekanismItems.MUFFLING_UPGRADE.get())),
                "A stock machine accepts only supported upgrade types");
        var named = new ItemStack(MekanismItems.SPEED_UPGRADE.get(), 3).setHoverName(Component.literal("legacy speed"));
        var oldSave = new CompoundTag();
        oldSave.put("first", named.copyWithCount(1).save(new CompoundTag()));
        oldSave.put("upgrade_input", named.save(new CompoundTag()));
        oldSave.put("upgrade_output", named.copyWithCount(2).save(new CompoundTag()));
        parts.deserializeNBT(oldSave);
        test.assertTrue(page.installed(0) == 1 && ItemStack.matches(page.input().getItem(), named)
                        && page.output().getItem().getCount() == 2, "Read existing device and queue NBT into the live native slots");
        menu.removed(player);
        test.runAfterDelay(9, () -> {
            int progress = page.progress();
            test.assertTrue(progress > 0 && progress < 1000, "The closed menu keeps installing");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MekanismItems.BASIC_TIER_INSTALLER.get()));
            test.assertTrue(RedstoneFactoryGameTest.useInstaller(player, machine.getBlockPos()).consumesAction(),
                    "Upgrade the machine with a partially installed stack");
            var factory = (RedstoneFactoryTile) test.getBlockEntity(POS);
            var loaded = (RedstoneFactoryTile) CrossSmelterGameTest.readRegion(test, factory);
            test.getLevel().setBlockEntity(loaded);
            var reopened = (RedstoneFactoryMenu) loaded.createMenu(44, player.getInventory(), player);
            var state = reopened.thermalUpgrades();
            test.assertTrue(state.progress() == progress && state.installed(0) == 1 && state.output().getItem().getCount() == 2,
                    "Preserve the native timer and both slots across upgrades and region readback");
            reopened.clickMenuButton(player, State.OPEN);
            test.runAfterDelay(15, () -> {
                test.assertTrue(state.installed(0) == 4 && !state.input().hasItem()
                                && reopened.clickMenuButton(player, State.REMOVE + 1)
                                && ItemStack.matches(state.output().getItem(), named.copyWithCount(6)),
                        "Finish only the remaining ticks and return the original tagged items");
                System.out.println("MKE_NATIVE_UPGRADES_LEGACY_OK idle progress, upgrade, region read and tags");
                test.succeed();
            });
        });
    }
}
