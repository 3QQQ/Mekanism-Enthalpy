package dev.mekenthalpy.mixin;

import mekanism.common.tile.prefab.TileEntityProgressMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityProgressMachine.class, remap = false)
public interface NativeProgressTimingAccessor {
    @Accessor("operatingTicks")
    void mekenthalpy$restoreProgress(int ticks);

    @Accessor("baseTicksRequired")
    int mekenthalpy$baseTicksRequired();
}
