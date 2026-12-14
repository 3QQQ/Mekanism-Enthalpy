package dev.mekenthalpy.integration.mekanism;

import mekanism.common.inventory.container.MekanismContainer;

/** A generator with a Mekanism energy buffer. */
public interface NativeGenerator {
    default void mekenthalpy$trackOutput(MekanismContainer menu) {
    }

    interface OutputLimit extends NativeGenerator {
        long mekenthalpy$maxOutput();
    }

    interface Gas extends NativeGenerator {
        long mekenthalpy$lastEfficientGasProduction();
    }

    interface LiquidFuel extends NativeGenerator {
    }

    interface ThermalConversion extends NativeGenerator {
    }

    interface SteamTurbine extends ThermalConversion {
        long getProductionRate();

        double getMaxProduction();
    }

    interface Heat extends LiquidFuel, ThermalConversion {
    }

    interface BioFuel extends LiquidFuel {
        long mekenthalpy$lastBioProduction();

        void mekenthalpy$trackBioProduction(MekanismContainer menu);
    }

    interface Renewable extends NativeGenerator {
        long mekenthalpy$lastProduction();
    }

    interface ProductionMeter extends Renewable {
        void mekenthalpy$recordProduction(long accepted);
    }

    interface BoostableRenewable extends Renewable {
    }

    interface Solar extends BoostableRenewable {
    }

    interface Lunar extends BoostableRenewable {
    }

    interface Wind extends Renewable {
        long mekenthalpy$displayWindProduction(long nominal);
    }
}
