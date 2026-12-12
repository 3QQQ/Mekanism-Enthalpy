package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.upgrade.MachineUpgrades.Stats;
import dev.mekenthalpy.upgrade.MultiblockUpgrades;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.common.capabilities.chemical.VariableCapacityChemicalTank;
import mekanism.common.capabilities.energy.VariableCapacityEnergyContainer;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.lib.multiblock.MultiblockData;
import net.neoforged.neoforge.fluids.FluidStack;

/** Keeps native sided access and capacity suppliers for structure-owned buffers. */
public final class MultiblockCapacities {
    private final List<Capacity> buffers = new ArrayList<>();

    public interface Holder {
        MultiblockCapacities mekenthalpy$capacities();
    }

    private static MultiblockCapacities of(MultiblockData data) {
        return ((Holder) data).mekenthalpy$capacities();
    }

    public static boolean supportsFluids(MultiblockData data) {
        return of(data).buffers.stream().anyMatch(capacity -> capacity.medium == Medium.FLUID
                && capacity.nativeCapacity.getAsLong() < Integer.MAX_VALUE);
    }

    public static boolean supportsChemicals(MultiblockData data) {
        return of(data).buffers.stream().anyMatch(capacity -> capacity.medium == Medium.CHEMICAL
                && capacity.nativeCapacity.getAsLong() < Long.MAX_VALUE);
    }

    public static void track(MultiblockData data, MekanismContainer menu) {
        of(data).buffers.forEach(capacity -> capacity.track(menu));
    }

    public static boolean fits(MultiblockData data, Stats current, Stats next) {
        return of(data).buffers.stream().allMatch(capacity -> capacity.fits(current, next));
    }

    private enum Medium {
        ENERGY, FLUID, CHEMICAL
    }

    private static final class Capacity {
        private final MultiblockData data;
        private final LongSupplier nativeCapacity;
        private final LongSupplier stored;
        private final Medium medium;
        private long clientCapacity = -1;

        private Capacity(MultiblockData data, LongSupplier nativeCapacity, LongSupplier stored, Medium medium) {
            this.data = data;
            this.nativeCapacity = nativeCapacity;
            this.stored = stored;
            this.medium = medium;
            // Register the actual buffer before a MergedTank wraps its sided handlers.
            of(data).buffers.add(this);
        }

        private long value() {
            var level = data.getLevel();
            if (level != null && level.isClientSide() && clientCapacity >= 0) {
                return clientCapacity;
            }
            return scaled(nativeCapacity.getAsLong(), MultiblockUpgrades.activeStats(data));
        }

        private long scaled(long base, Stats stats) {
            if (stats == null) return base;
            return switch (medium) {
                case ENERGY -> stats.energyCapacity(base);
                case FLUID -> stats.processingFluidCapacity((int) base);
                case CHEMICAL -> stats.processingChemicalCapacity(base);
            };
        }

        private boolean fits(Stats current, Stats next) {
            long base = nativeCapacity.getAsLong();
            long capacity = scaled(base, next);
            return stored.getAsLong() <= capacity || capacity >= scaled(base, current);
        }

        private void track(MekanismContainer menu) {
            menu.track(SyncableLong.create(this::value, value -> clientCapacity = value));
        }
    }

    public static final class Energy extends VariableCapacityEnergyContainer {
        private final Capacity capacity;

        public Energy(MultiblockData data, LongSupplier base, Predicate<AutomationType> canExtract,
                Predicate<AutomationType> canInsert, IContentsListener listener) {
            super(base, canExtract, canInsert, listener);
            capacity = new Capacity(data, base, this::getEnergy, Medium.ENERGY);
        }

        @Override
        public long getMaxEnergy() {
            return capacity == null ? super.getMaxEnergy() : capacity.value();
        }
    }

    public static final class Fluid extends VariableCapacityFluidTank {
        private final Capacity capacity;

        public Fluid(MultiblockData data, IntSupplier base, Predicate<FluidStack> validator, IContentsListener listener, boolean input) {
            super(base, input ? data.notExternalFormedBiPred() : data.formedBiPred(),
                    input ? data.formedBiPred() : data.notExternalFormedBiPred(), validator, listener);
            capacity = new Capacity(data, base::getAsInt, this::getFluidAmount, Medium.FLUID);
        }

        @Override
        public int getCapacity() {
            return capacity == null ? super.getCapacity() : (int) capacity.value();
        }
    }

    public static final class Chemical extends VariableCapacityChemicalTank {
        private final Capacity capacity;

        public Chemical(MultiblockData data, LongSupplier base, Predicate<ChemicalStack> validator,
                IContentsListener listener, boolean input) {
            super(base, input ? data.notExternalFormedBiPred() : data.formedBiPred(),
                    input ? data.formedBiPred() : data.notExternalFormedBiPred(), validator, null, listener);
            capacity = new Capacity(data, base, this::getStored, Medium.CHEMICAL);
        }

        @Override
        public long getCapacity() {
            return capacity == null ? super.getCapacity() : capacity.value();
        }
    }
}
