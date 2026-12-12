package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekProcessing;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = TileEntityProgressMachine.class, remap = false)
abstract class MekSingleTimeMixin implements MekProcessing.NativeClock {
    @Shadow protected int baseTicksRequired;

    @Override
    public int mekenthalpy$baseDuration() {
        return baseTicksRequired;
    }
}
