package dev.mekenthalpy.integration.mekanism;

import mekanism.common.inventory.container.MekanismContainer;

public interface AugmentableEnergyBuffer {
    long nativeCapacity();

    void restoreEnergy(long energy);

    void trackCapacity(MekanismContainer menu);
}
