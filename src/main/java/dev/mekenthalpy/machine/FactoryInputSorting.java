package dev.mekenthalpy.machine;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

final class FactoryInputSorting {
    private FactoryInputSorting() {
    }

    static Optional<FluidStack> commonFluid(List<FluidStack> feeds) {
        FluidStack sample = FluidStack.EMPTY;
        for (var feed : feeds) {
            if (feed.isEmpty()) {
                continue;
            }
            if (!sample.isEmpty() && !FluidStack.isSameFluidSameComponents(sample, feed)) {
                return Optional.empty();
            }
            sample = feed;
        }
        return Optional.of(sample);
    }

    static void single(List<SealableInputSlot> inputs, ToIntFunction<ItemStack> dose) {
        sort(inputs.stream().map(List::of).toList(), samples -> new int[]{dose.applyAsInt(samples.getFirst())});
    }

    static void sort(List<List<SealableInputSlot>> candidates, Function<List<ItemStack>, int[]> recipe) {
        var rows = candidates.stream().filter(row -> row.stream().noneMatch(SealableInputSlot::sealed)).toList();
        if (rows.size() < 2) {
            return;
        }
        int columns = rows.getFirst().size();
        var samples = new ItemStack[columns];
        Arrays.fill(samples, ItemStack.EMPTY);
        var totals = new int[columns];
        for (var row : rows) {
            for (int column = 0; column < columns; column++) {
                var stack = row.get(column).getStack();
                if (stack.isEmpty()) {
                    continue;
                }
                if (!samples[column].isEmpty() && !ItemStack.isSameItemSameComponents(samples[column], stack)) {
                    return;
                }
                samples[column] = stack;
                totals[column] += stack.getCount();
            }
        }
        if (samples[0].isEmpty()) {
            return;
        }
        var doses = recipe.apply(Arrays.asList(samples));
        if (doses == null || doses[0] < 1) {
            return;
        }
        int occupied = rows.size();
        for (int column = 0; column < columns; column++) {
            if (doses[column] > 0) {
                occupied = Math.min(occupied, totals[column] / doses[column]);
            } else if (doses[column] == 0 && totals[column] > 0) {
                return;
            }
        }
        if (occupied == 0) {
            return;
        }
        // Prefer the lines already holding their main input. This keeps established seed sources in place.
        var ordered = rows.stream().sorted((first, second) -> Boolean.compare(first.getFirst().isEmpty(), second.getFirst().isEmpty())).toList();
        var target = new int[columns][ordered.size()];
        for (int column = 0; column < columns; column++) {
            if (doses[column] <= 0) {
                continue;
            }
            int remaining = totals[column];
            for (int row = 0; row < ordered.size(); row++) {
                var slot = ordered.get(row).get(column);
                int reserved = Math.max(0, occupied - row - 1) * doses[column];
                int suggested = row < occupied ? (remaining + occupied - row - 1) / (occupied - row) : remaining;
                int count = Math.min(Math.min(suggested, remaining - reserved), slot.getLimit(samples[column]));
                if (row < occupied && count < doses[column]) {
                    return;
                }
                target[column][row] = count;
                remaining -= count;
            }
            if (remaining != 0) {
                return;
            }
        }
        for (int column = 0; column < columns; column++) {
            // A negative dose leaves an optional catalyst in the line where it was installed.
            if (doses[column] < 0) {
                continue;
            }
            for (int row = 0; row < ordered.size(); row++) {
                var slot = ordered.get(row).get(column);
                if (slot.getCount() != target[column][row]) {
                    slot.setStack(samples[column].copyWithCount(target[column][row]));
                }
            }
        }
    }
}
