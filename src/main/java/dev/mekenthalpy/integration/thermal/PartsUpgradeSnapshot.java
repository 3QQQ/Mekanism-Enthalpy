package dev.mekenthalpy.integration.thermal;

import net.minecraft.nbt.CompoundTag;

/** Supplies the saved cross-mod parts to Mekanism's native machine upgrade. */
public interface PartsUpgradeSnapshot {
    CompoundTag mekenthalpy$partsSnapshot();
}
