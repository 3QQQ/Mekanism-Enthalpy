package dev.mekenthalpy.machine;

import dev.mekenthalpy.recipe.AdaptiveProcessingRecipes.ProcessingIndex;
import java.util.List;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Plan a single external insertion on a combined face. Slot order is not recipe order. */
final class AlloyInputRouting {
    private static final int[][] PAIR = {{0, 1}, {1, 0}};
    private static final int[][] TRIPLE = {{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {2, 1, 0}, {1, 2, 0}, {2, 0, 1}};

    private AlloyInputRouting() {}

    /** One empty physical slot takes the new stack. Only earlier, uncommitted grouped deliveries may move. */
    record Plan(List<SealableInputSlot> slots, ItemStack[] arranged, int[] order, int inserted, int score) {
        ItemStack apply(ItemStack incoming, Action action) {
            if (action.execute()) {
                // The capacity, role and ownership of every destination have already been checked.
                // Clear the moving sources first. Copies in the plan never alias mutable slot contents.
                for (int i = 0; i < order.length; i++) {
                    if (order[i] != i && !slots.get(i).isEmpty()) slots.get(i).setStackUnchecked(ItemStack.EMPTY);
                }
                for (int i = 0; i < order.length; i++) {
                    var slot = slots.get(i);
                    if (slot.isEmpty() && !arranged[i].isEmpty()) {
                        slot.setStackUnchecked(arranged[i]);
                        slot.allowReassignment();
                    }
                }
            }
            return incoming.copyWithCount(incoming.getCount() - inserted);
        }
    }

    @Nullable
    static Plan plan(List<SealableInputSlot> slots, int opening, ItemStack stack, ProcessingIndex index,
            Predicate<ItemStack> catalyst) {
        if (stack.isEmpty() || SealableInputSlot.isSeal(stack) || !slots.get(opening).isEmpty() || slots.getFirst().sealed()) return null;
        Plan best = null;
        for (int[] order : slots.size() == 2 ? PAIR : TRIPLE) {
            // order[destination] is the source index. An empty source other than the opening
            // cannot account for a new occupied slot in the handler's insertion simulation.
            if (order[opening] != opening && slots.get(order[opening]).isEmpty()) continue;
            int moved = 0;
            int amount = 0;
            var next = new ItemStack[slots.size()];
            boolean valid = true;
            for (int i = 0; i < order.length; i++) {
                var target = slots.get(i);
                var source = slots.get(order[i]);
                boolean incoming = order[i] == opening;
                if (order[i] != i && (source.sealed() || target.sealed() || !incoming && !source.isEmpty() && !source.canReassign())) {
                    valid = false;
                    break;
                }
                var part = incoming ? stack : source.recipeStack();
                if (incoming) {
                    amount = Math.min(stack.getCount(), target.getLimit(stack));
                    if (amount <= 0) {
                        valid = false;
                        break;
                    }
                    part = stack.copyWithCount(amount);
                } else if (order[i] != i && !part.isEmpty()) {
                    if (part.getCount() > target.getLimit(part)) {
                        valid = false;
                        break;
                    }
                    moved++;
                    part = part.copy();
                }
                next[i] = part;
            }
            if (!valid) continue;
            int rank = rank(next, slots, index, catalyst);
            if (rank < 0) continue;
            int score = rank - moved;
            if (best == null || score > best.score()) {
                best = new Plan(slots, next, order, amount, score);
                if (score == 30) break;
            }
        }
        return best;
    }

    private static int rank(ItemStack[] row, List<SealableInputSlot> slots, ProcessingIndex index, Predicate<ItemStack> catalyst) {
        var main = row[0];
        var second = row[1];
        var third = row.length == 3 ? row[2] : ItemStack.EMPTY;
        int rank = -1;
        for (var entry : main.isEmpty() ? index.all() : index.candidates(main)) {
            var recipe = entry.holder().value();
            if (recipe.resumeOnly() || !main.isEmpty() && !recipe.scrap().ingredient().test(main)) continue;
            var flux = recipe.flux().orElse(null);
            var additive = recipe.additive().orElse(null);
            if (flux != null) {
                if (slots.get(1).sealed() || !second.isEmpty() && !flux.ingredient().test(second)) continue;
            } else if (!second.isEmpty() && (!recipe.mineral().map(m -> m.allowCatalyst()).orElse(false) || !catalyst.test(second))) {
                continue;
            }
            if (additive == null ? !third.isEmpty() : row.length < 3 || slots.get(2).sealed()
                    || !third.isEmpty() && !additive.ingredient().test(third)) continue;
            if (main.isEmpty() || flux != null && second.isEmpty() || additive != null && third.isEmpty()) {
                rank = Math.max(rank, 10);
            } else if (main.getCount() < recipe.scrap().count() || flux != null && second.getCount() < flux.count()
                    || additive != null && third.getCount() < additive.count()) {
                rank = 20;
            } else {
                return 30;
            }
        }
        return rank;
    }
}
