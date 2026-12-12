package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.fluid.FluidTankWrapper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = FluidTankWrapper.class, remap = false)
abstract class MekCarriedFluidWrapperMixin implements MekCarriedParts.Storage {
    @Shadow @Final private IExtendedFluidTank internal;

    @Override
    public void mekenthalpy$setItemMultiplier(double multiplier) {
        if (internal instanceof MekCarriedParts.Storage storage) {
            storage.mekenthalpy$setItemMultiplier(multiplier);
        }
    }
}
