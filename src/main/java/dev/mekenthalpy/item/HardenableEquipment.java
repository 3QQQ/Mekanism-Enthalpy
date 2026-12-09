package dev.mekenthalpy.item;

import dev.mekenthalpy.upgrade.MachineUpgrades.InstallResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/** The existing integral component of an item and its safe downgrade check. */
public interface HardenableEquipment {
    default boolean supportsHardening() {
        return true;
    }

    boolean isHardened(ItemStack stack);

    default ItemStack integralPart(ItemStack stack) {
        return isHardened(stack) ? EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack() : ItemStack.EMPTY;
    }

    default InstallResult installIntegral(ServerLevel level, ItemStack stack, ItemStack source) {
        if (!source.is(EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.get())) {
            return InstallResult.WRONG_MACHINE;
        }
        if (isHardened(stack)) {
            return InstallResult.OCCUPIED_SLOT;
        }
        setHardened(stack, true);
        return InstallResult.INSTALLED;
    }

    void setHardened(ItemStack stack, boolean hardened);

    boolean canRemoveHardening(ItemStack stack);
}
