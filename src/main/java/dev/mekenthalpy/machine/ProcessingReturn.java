package dev.mekenthalpy.machine;

import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.world.item.ItemStack;

final class ProcessingReturn {
    private ProcessingReturn() {
    }

    static boolean fits(InputInventorySlot input, int consumed, ItemStack product) {
        if (product.isEmpty() || SealableInputSlot.isSeal(product)) {
            return false;
        }
        var held = input.getStack();
        int remaining = held.getCount() - consumed;
        return (remaining == 0 || remaining > 0 && ItemStack.isSameItemSameComponents(held, product))
                && remaining + product.getCount() <= input.getLimit(product);
    }

    /** Commit only after the original input was consumed and the reserved space is free. */
    static void insert(InputInventorySlot input, ItemStack product) {
        input.setStack(product.copyWithCount(input.getStack().getCount() + product.getCount()));
    }
}
