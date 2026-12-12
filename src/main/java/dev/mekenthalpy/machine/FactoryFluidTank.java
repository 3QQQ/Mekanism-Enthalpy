package dev.mekenthalpy.machine;

import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.fluid.IExtendedFluidTank;
import net.neoforged.neoforge.fluids.FluidStack;

/** A factory port backed by the original persisted tanks, in their original order. */
public final class FactoryFluidTank implements IExtendedFluidTank {
    private final List<IExtendedFluidTank> storage;

    FactoryFluidTank(List<IExtendedFluidTank> storage) {
        this.storage = List.copyOf(storage);
    }

    private FluidStack firstFluid() {
        for (var tank : storage) {
            if (!tank.isEmpty()) {
                return tank.getFluid();
            }
        }
        return FluidStack.EMPTY;
    }

    @Override
    public FluidStack getFluid() {
        FluidStack first = firstFluid();
        return first.isEmpty() ? first : first.copyWithAmount(amountOf(first));
    }

    @Override
    public boolean isEmpty() {
        return firstFluid().isEmpty();
    }

    int amountOf(FluidStack fluid) {
        long amount = 0;
        for (var tank : storage) {
            if (tank.isFluidEqual(fluid)) {
                amount += tank.getFluidAmount();
            }
        }
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }

    public List<FluidStack> contents() {
        var contents = new ArrayList<FluidStack>();
        for (var tank : storage) {
            FluidStack fluid = tank.getFluid();
            if (fluid.isEmpty()) {
                continue;
            }
            var existing = contents.stream().filter(stack -> FluidStack.isSameFluidSameComponents(stack, fluid)).findFirst();
            if (existing.isPresent()) {
                FluidStack stack = existing.get();
                stack.setAmount((int) Math.min((long) stack.getAmount() + fluid.getAmount(), Integer.MAX_VALUE));
            } else {
                contents.add(fluid.copy());
            }
        }
        return contents;
    }

    @Override
    public int getCapacity() {
        long capacity = 0;
        for (var tank : storage) {
            capacity += tank.getCapacity();
        }
        return (int) Math.min(capacity, Integer.MAX_VALUE);
    }

    @Override
    public int getNeeded() {
        long space = getCapacity();
        for (var tank : storage) {
            space -= tank.getFluidAmount();
        }
        return (int) Math.max(0, space);
    }

    @Override
    public boolean isFluidValid(FluidStack stack) {
        return storage.getFirst().isFluidValid(stack);
    }

    @Override
    public FluidStack insert(FluidStack stack, Action action, AutomationType automation) {
        FluidStack first = firstFluid();
        if (stack.isEmpty() || !first.isEmpty() && !FluidStack.isSameFluidSameComponents(first, stack)) {
            return stack;
        }
        int offered = Math.min(getNeeded(), stack.getAmount());
        FluidStack remaining = stack.copyWithAmount(offered);
        for (var tank : storage) {
            if (remaining.isEmpty()) {
                break;
            }
            remaining = tank.insert(remaining, action, automation);
        }
        return stack.copyWithAmount(stack.getAmount() - offered + remaining.getAmount());
    }

    @Override
    public FluidStack extract(int amount, Action action, AutomationType automation) {
        return extractMatching(firstFluid(), amount, action, automation);
    }

    FluidStack extractMatching(FluidStack fluid, int amount, Action action, AutomationType automation) {
        if (fluid.isEmpty() || amount <= 0) {
            return FluidStack.EMPTY;
        }
        // Hold a copy since extraction can empty the first tank.
        FluidStack result = fluid.copy();
        int remaining = amount;
        for (var tank : storage) {
            if (tank.isFluidEqual(result)) {
                remaining -= tank.extract(remaining, action, automation).getAmount();
                if (remaining == 0) {
                    break;
                }
            }
        }
        return result.copyWithAmount(amount - remaining);
    }

    @Override
    public void setStack(FluidStack stack) {
        if (!stack.isEmpty() && !isFluidValid(stack)) {
            throw new IllegalArgumentException("Invalid fluid for factory port");
        }
        setStackUnchecked(stack);
    }

    @Override
    public void setStackUnchecked(FluidStack stack) {
        int remaining = stack.getAmount();
        for (int i = 0; i < storage.size(); i++) {
            var tank = storage.get(i);
            // Preserve an overfilled port if a caller restores a stack above the current capacity.
            int amount = i == storage.size() - 1 ? remaining : Math.min(remaining, tank.getCapacity());
            tank.setStackUnchecked(stack.copyWithAmount(amount));
            remaining -= amount;
        }
    }

    @Override
    public int setStackSize(int amount, Action action) {
        FluidStack fluid = getFluid();
        int stored = fluid.getAmount();
        if (stored == 0) {
            return 0;
        }
        int change = Math.max(0, amount) - stored;
        if (change < 0) {
            return stored - extractMatching(fluid, -change, action, AutomationType.INTERNAL).getAmount();
        }
        if (change > 0) {
            return stored + change - insert(fluid.copyWithAmount(change), action, AutomationType.INTERNAL).getAmount();
        }
        return stored;
    }

    @Override
    public void onContentsChanged() {
        storage.getFirst().onContentsChanged();
    }
}
