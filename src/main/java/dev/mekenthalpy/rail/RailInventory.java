package dev.mekenthalpy.rail;

import java.util.function.Predicate;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class RailInventory {
    private RailInventory() {
    }

    static int moveEnergy(IEnergyStorage from, IEnergyStorage to, int limit) {
        int offered = Math.clamp(from.extractEnergy(limit, true), 0, limit);
        int amount = Math.clamp(to.receiveEnergy(offered, true), 0, offered);
        if (amount <= 0) {
            return 0;
        }
        int extracted = from.extractEnergy(amount, false);
        int stored = to.receiveEnergy(extracted, false);
        if (stored < extracted) {
            if (from instanceof Battery battery) {
                battery.refund(extracted - stored);
            } else {
                from.receiveEnergy(extracted - stored, false);
            }
        }
        return stored;
    }

    static void setFluid(FluidTank tank, FluidStack fluid) {
        tank.setFluid(fluid.copyWithAmount(Math.min(fluid.getAmount(), tank.getCapacity())));
    }

    static final class Battery extends EnergyStorage {
        private final Runnable changed;

        Battery(Runnable changed) {
            super(RailTransport.ENERGY_CAPACITY, RailTransport.ENERGY_RATE);
            this.changed = changed;
        }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            if (energy >= capacity) {
                return 0;
            }
            int received = super.receiveEnergy(Math.max(0, amount), simulate);
            if (!simulate && received > 0) {
                changed.run();
            }
            return received;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            int extracted = super.extractEnergy(Math.max(0, amount), simulate);
            if (!simulate && extracted > 0) {
                changed.run();
            }
            return extracted;
        }

        void load(int stored) {
            energy = Mth.clamp(stored, 0, capacity);
        }

        void loadCargo(int stored) {
            energy = Mth.clamp(stored, 0, RailTransport.MAX_ENERGY_CARGO);
        }

        private void refund(int amount) {
            energy += amount;
            changed.run();
        }

        void resize(int maximum, int rate) {
            capacity = maximum;
            maxReceive = rate;
            maxExtract = rate;
        }
    }

    static final class CargoTank extends FluidTank {
        CargoTank(Predicate<FluidStack> validator) {
            super(RailTransport.FLUID_CAPACITY, validator);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return getFluidAmount() >= getCapacity() ? 0 : super.fill(resource, action);
        }

        void loadCargo(FluidStack cargo) {
            setFluid(cargo.copyWithAmount(Math.min(cargo.getAmount(), RailTransport.MAX_FLUID_CARGO)));
        }
    }
}
