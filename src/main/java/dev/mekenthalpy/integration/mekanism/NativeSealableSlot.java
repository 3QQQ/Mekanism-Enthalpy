package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.item.EnthalpyItems;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.world.item.ItemStack;

public interface NativeSealableSlot {
    void mekenthalpy$enableSeal();

    boolean mekenthalpy$supportsSeal();

    static boolean isSeal(ItemStack stack) {
        return stack.is(EnthalpyItems.SLOT_SEAL.get());
    }

    static boolean sealed(IInventorySlot slot, ItemStack stack) {
        return slot instanceof NativeSealableSlot input && input.mekenthalpy$supportsSeal() && isSeal(stack);
    }
}
