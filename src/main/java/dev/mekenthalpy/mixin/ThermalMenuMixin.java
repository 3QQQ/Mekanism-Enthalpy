package dev.mekenthalpy.mixin;

import cofh.core.common.block.entity.BlockEntityCoFH;
import cofh.core.common.inventory.ContainerMenuCoFH;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(targets = "cofh.core.common.inventory.BlockEntityCoFHMenu", remap = false)
abstract class ThermalMenuMixin extends ContainerMenuCoFH implements ThermalUpgradeMenu {
    @Shadow @Final protected BlockEntityCoFH baseTile;
    @Unique private State mekenthalpy$upgrades;

    protected ThermalMenuMixin(MenuType<?> type, int id, Inventory inventory, Player player) {
        super(type, id, inventory, player);
    }

    @Override
    protected void bindAugmentSlots(Container inventory, int startIndex, int numSlots) {
        super.bindAugmentSlots(inventory, startIndex, numSlots);
        var parts = MachineParts.get(baseTile);
        if (mekenthalpy$upgrades == null && parts != null && parts.supportedThermalUpgrades() > 0) {
            mekenthalpy$upgrades = new State(parts, player, parts.supportedThermalUpgrades());
            addSlot(mekenthalpy$upgrades.input());
            addSlot(mekenthalpy$upgrades.output());
            for (var tracker : mekenthalpy$upgrades.trackers()) {
                addDataSlot(tracker);
            }
        }
    }

    @Override
    public State thermalUpgrades() {
        return mekenthalpy$upgrades;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        return (mekenthalpy$upgrades != null && mekenthalpy$upgrades.handleButton(player, button))
                || super.clickMenuButton(player, button);
    }

    @Override
    protected boolean performMerge(int index, ItemStack stack) {
        if (mekenthalpy$upgrades != null) {
            var slot = slots.get(index);
            if (mekenthalpy$upgrades.isUpgradeSlot(slot)) {
                return slot.mayPickup(player) && super.performMerge(index, stack);
            }
            if (slot.container == player.getInventory() && mekenthalpy$upgrades.input().mayPlace(stack)) {
                int target = mekenthalpy$upgrades.input().index;
                return moveItemStackTo(stack, target, target + 1, false);
            }
        }
        return super.performMerge(index, stack);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return (mekenthalpy$upgrades == null || !mekenthalpy$upgrades.isUpgradeSlot(slot))
                && super.canTakeItemForPickAll(stack, slot);
    }
}
