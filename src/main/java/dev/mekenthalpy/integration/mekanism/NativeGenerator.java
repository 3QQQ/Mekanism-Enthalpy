package dev.mekenthalpy.integration.mekanism;

import mekanism.common.inventory.container.MekanismContainer;

/** A generator which hands its native output budget to Mekanism's cable emitter. */
public interface NativeGenerator {
    long getMaxOutput();

    void mekenthalpy$trackOutput(MekanismContainer menu);

    interface Renewable extends NativeGenerator {
        long mekenthalpy$lastProduction();
    }

    interface ProductionMeter extends Renewable {
        void mekenthalpy$recordProduction(long accepted);
    }

    interface Wind extends Renewable {
        long mekenthalpy$displayWindProduction(long nominal);
    }
}
