package dev.mekenthalpy.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "com.glodblock.github.appflux.config.AFConfig", remap = false)
public interface Ae2FluxRateAccessor {
    @Invoker("getFluxPerByte")
    static int mekenthalpy$fluxPerByte() {
        throw new AssertionError();
    }
}
