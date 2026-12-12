package dev.mekenthalpy.factory;

import cofh.lib.common.energy.EnergyStorageCoFH;
import java.util.function.IntConsumer;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.ModList;

/** A factory's stored FE. The Forge buffer can recover a save with CoFH Core absent. */
record FactoryEnergy(IEnergyStorage storage, IntConsumer resize, IntConsumer setStored) {
    static FactoryEnergy create(int capacity) {
        if (ModList.get().isLoaded("cofh_core")) {
            return CoFH.create(capacity);
        }
        var fallback = new FallbackStorage(capacity);
        return new FactoryEnergy(fallback, fallback::resize, fallback::setStored);
    }

    int stored() {
        return storage.getEnergyStored();
    }

    void restore(int amount, int capacity) {
        resize.accept(capacity);
        setStored.accept(amount);
    }

    int receive(int amount, int capacity) {
        resize.accept(capacity);
        return storage.receiveEnergy(amount, false);
    }

    void debit(int amount) {
        setStored.accept(stored() - amount);
    }

    private static final class CoFH {
        private static FactoryEnergy create(int capacity) {
            var energy = new EnergyStorageCoFH(capacity, Integer.MAX_VALUE, 0);
            return new FactoryEnergy(energy, energy::setCapacity, energy::setEnergyStored);
        }
    }

    private static final class FallbackStorage extends EnergyStorage {
        private FallbackStorage(int capacity) {
            super(capacity, Integer.MAX_VALUE, 0);
        }

        private void resize(int capacity) {
            this.capacity = capacity;
        }

        private void setStored(int stored) {
            energy = stored;
        }
    }
}
