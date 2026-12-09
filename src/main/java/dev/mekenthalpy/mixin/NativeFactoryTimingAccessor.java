package dev.mekenthalpy.mixin;

import mekanism.common.tile.factory.TileEntityFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityFactory.class, remap = false)
public interface NativeFactoryTimingAccessor {
    @Accessor("progress")
    int[] mekenthalpy$laneProgress();

    @Accessor("BASE_TICKS_REQUIRED")
    static int mekenthalpy$baseTicksRequired() {
        throw new AssertionError("Mixin accessor not applied");
    }
}
