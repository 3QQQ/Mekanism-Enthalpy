package dev.mekenthalpy.integration.mekanism;

/** Marks a cache whose baseline is an external, standalone-machine batch-size multiplier. */
public interface ExternalMachineBatch {
    void mekenthalpy$markExternalBatch();

    boolean mekenthalpy$hasExternalBatch();
}
