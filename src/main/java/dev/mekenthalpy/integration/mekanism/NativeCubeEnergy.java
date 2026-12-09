package dev.mekenthalpy.integration.mekanism;

import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.TileEntityEnergyCube;

public interface NativeCubeEnergy extends AugmentableEnergyBuffer {
    void bind(TileEntityMekanism cube);

    default void bind(TileEntityEnergyCube cube) {
        bind((TileEntityMekanism) cube);
    }

    long outputRate(long nativeRate);
}
