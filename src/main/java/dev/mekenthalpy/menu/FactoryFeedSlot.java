package dev.mekenthalpy.menu;

import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

/** Allows players to install and retrieve the native seal while the item ports bypass it. */
final class FactoryFeedSlot extends SlotItemHandler {
    FactoryFeedSlot(IItemHandler inventory, int index, int x, int y) {
        super(inventory, index, x, y);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return ThermalEndpoints.isSlotSeal(stack) ? !hasItem()
                : !ThermalEndpoints.isSlotSeal(getItem()) && super.mayPlace(stack);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return ThermalEndpoints.isSlotSeal(stack) ? 1 : super.getMaxStackSize(stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return ThermalEndpoints.isSlotSeal(getItem()) || super.mayPickup(player);
    }

    @Override
    public ItemStack remove(int amount) {
        if (amount > 0 && ThermalEndpoints.isSlotSeal(getItem())) {
            var remaining = getItem().copy();
            var taken = remaining.split(amount);
            set(remaining);
            return taken;
        }
        return super.remove(amount);
    }
}
