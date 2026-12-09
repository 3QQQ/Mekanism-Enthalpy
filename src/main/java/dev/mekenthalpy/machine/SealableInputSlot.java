package dev.mekenthalpy.machine;

import dev.mekenthalpy.item.EnthalpyItems;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.world.item.ItemStack;

final class SealableInputSlot extends InputInventorySlot {
    SealableInputSlot(Predicate<ItemStack> accepts, IContentsListener listener, int x, int y) {
        super(stack -> true, stack -> isSeal(stack) || accepts.test(stack), listener, x, y);
    }

    @Override
    public boolean isItemValidForInsertion(ItemStack stack, AutomationType source) {
        return isSeal(stack) ? source == AutomationType.MANUAL && isEmpty()
                : !sealed() && super.isItemValidForInsertion(stack, source);
    }

    @Override
    public ItemStack extractItem(int amount, Action action, AutomationType source) {
        return sealed() && source != AutomationType.MANUAL ? ItemStack.EMPTY : super.extractItem(amount, action, source);
    }

    boolean sealed() {
        return isSeal(getStack());
    }

    ItemStack recipeStack() {
        return sealed() ? ItemStack.EMPTY : getStack();
    }

    static boolean isSeal(ItemStack stack) {
        return stack.is(EnthalpyItems.SLOT_SEAL.get());
    }
}
