package dev.mekenthalpy.machine;

import dev.mekenthalpy.recipe.MachineRecipeIndex;
import java.util.List;
import java.util.function.BiPredicate;
import mekanism.common.inventory.slot.InputInventorySlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;

final class ProcessingReturn {
    private ProcessingReturn() {
    }

    /** Only queried by the menu. MachineRecipeIndex replaces its immutable list on reload. */
    static final class Routes<R extends Recipe<?>> {
        private final BiPredicate<R, R> accepts;
        private List<MachineRecipeIndex.Entry<R>> checked;
        private boolean available;

        Routes(BiPredicate<R, R> accepts) {
            this.accepts = accepts;
        }

        boolean available(List<MachineRecipeIndex.Entry<R>> recipes) {
            if (checked != recipes) {
                available = recipes.stream().anyMatch(first -> recipes.stream()
                        .anyMatch(second -> accepts.test(first.holder().value(), second.holder().value())));
                checked = recipes;
            }
            return available;
        }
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
