package dev.mekenthalpy.factory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntPredicate;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandlerModifiable;

final class FactoryInputSorting {
    private FactoryInputSorting() {
    }

    static void sort(IItemHandlerModifiable inventory, int lines, int rows, IntPredicate idle,
                     Function<List<ItemStack>, ThermalFactoryPlan> findRecipe,
                     BiPredicate<Integer, ThermalFactoryPlan> canOutput) {
        var groups = new ArrayList<Feed>();
        var emptyLanes = new ArrayDeque<Integer>();
        for (int lane = 0; lane < lines; lane++) {
            if (!idle.test(lane)) {
                continue;
            }
            var stacks = new ArrayList<ItemStack>(rows);
            for (int row = 0; row < rows; row++) {
                stacks.add(inventory.getStackInSlot(row * lines + lane));
            }
            if (stacks.stream().allMatch(ItemStack::isEmpty)) {
                emptyLanes.add(lane);
                continue;
            }
            var feed = groups.stream().filter(group -> group.matches(stacks)).findFirst().orElse(null);
            if (feed == null) {
                // Competing multi-item recipes keep their current lanes. Their partial inputs may be ambiguous.
                if (rows > 1 && !groups.isEmpty()) {
                    return;
                }
                feed = new Feed(rows);
                groups.add(feed);
            }
            feed.add(lane, stacks);
        }

        groups.removeIf(feed -> !feed.plan(findRecipe, inventory.getSlotLimit(0), canOutput));
        for (int lane : emptyLanes) {
            Feed target = null;
            for (var feed : groups) {
                if (feed.readyLanes < feed.batches && canOutput.test(lane, feed.recipe)
                        && (target == null
                        || feed.batches * Math.max(1, target.readyLanes) > target.batches * Math.max(1, feed.readyLanes))) {
                    target = feed;
                }
            }
            if (target != null) {
                target.lanes.add(target.readyLanes++, lane);
            }
        }
        for (var feed : groups) {
            feed.distribute(inventory, lines);
        }
    }

    private static final class Feed {
        private final List<ItemStack> samples;
        private final int[] totals;
        private final int[] limits;
        private final List<Integer> lanes = new ArrayList<>();
        private ThermalFactoryPlan recipe;
        private List<Integer> doses;
        private int readyLanes;
        private int batches;
        private int batchesPerLane;

        private Feed(int rows) {
            samples = new ArrayList<>(Collections.nCopies(rows, ItemStack.EMPTY));
            totals = new int[rows];
            limits = new int[rows];
        }

        private boolean matches(List<ItemStack> stacks) {
            for (int row = 0; row < samples.size(); row++) {
                var stack = stacks.get(row);
                var sample = samples.get(row);
                if (!stack.isEmpty() && !sample.isEmpty() && !ItemStack.isSameItemSameTags(stack, sample)) {
                    return false;
                }
            }
            return true;
        }

        private void add(int lane, List<ItemStack> stacks) {
            lanes.add(lane);
            for (int row = 0; row < samples.size(); row++) {
                var stack = stacks.get(row);
                if (!stack.isEmpty()) {
                    samples.set(row, stack);
                    totals[row] += stack.getCount();
                }
            }
        }

        private boolean plan(Function<List<ItemStack>, ThermalFactoryPlan> findRecipe, int slotLimit,
                             BiPredicate<Integer, ThermalFactoryPlan> canOutput) {
            var combined = new ArrayList<ItemStack>(samples.size());
            for (int row = 0; row < samples.size(); row++) {
                var sample = samples.get(row);
                limits[row] = Math.min(slotLimit, sample.getMaxStackSize());
                combined.add(sample.copyWithCount(Math.min(totals[row], limits[row])));
            }
            recipe = findRecipe.apply(combined);
            if (recipe == null) {
                return false;
            }

            doses = recipe.inputCounts();
            batches = Integer.MAX_VALUE;
            batchesPerLane = Integer.MAX_VALUE;
            for (int row = 0; row < doses.size(); row++) {
                int count = doses.get(row);
                if (count == 0) {
                    if (totals[row] != 0) {
                        return false;
                    }
                    continue;
                }
                batches = Math.min(batches, totals[row] / count);
                batchesPerLane = Math.min(batchesPerLane, limits[row] / count);
            }
            if (batches <= 0 || batches == Integer.MAX_VALUE || batchesPerLane <= 0) {
                return false;
            }
            // Keep lanes whose guaranteed results can fit at the front of the allocation.
            var blocked = new ArrayList<Integer>();
            lanes.removeIf(lane -> {
                if (canOutput.test(lane, recipe)) {
                    return false;
                }
                blocked.add(lane);
                return true;
            });
            readyLanes = lanes.size();
            lanes.addAll(blocked);
            return true;
        }

        private void distribute(IItemHandlerModifiable inventory, int lines) {
            if (lanes.size() < 2 || readyLanes == 0) {
                return;
            }
            int activeLanes = Math.min(batches, readyLanes);
            int[] jobs = new int[lanes.size()];
            int remaining = batches;
            for (int lane = 0; lane < activeLanes; lane++) {
                int open = activeLanes - lane;
                jobs[lane] = Math.min(batchesPerLane, (remaining + open - 1) / open);
                remaining -= jobs[lane];
            }

            int[][] targets = new int[samples.size()][lanes.size()];
            for (int row = 0; row < samples.size(); row++) {
                int excess = totals[row];
                for (int lane = 0; lane < activeLanes; lane++) {
                    targets[row][lane] = jobs[lane] * doses.get(row);
                    excess -= targets[row][lane];
                }
                // Place leftover ingredients only after allotting the runnable batches.
                for (int lane = 0; lane < lanes.size() && excess > 0; lane++) {
                    int add = Math.min(excess, limits[row] - targets[row][lane]);
                    targets[row][lane] += add;
                    excess -= add;
                }
                if (excess != 0) {
                    return;
                }
            }

            for (int row = 0; row < samples.size(); row++) {
                for (int lane = 0; lane < lanes.size(); lane++) {
                    int slot = row * lines + lanes.get(lane);
                    var next = samples.get(row).copyWithCount(targets[row][lane]);
                    if (!ItemStack.matches(inventory.getStackInSlot(slot), next)) {
                        inventory.setStackInSlot(slot, next);
                    }
                }
            }
        }
    }
}

