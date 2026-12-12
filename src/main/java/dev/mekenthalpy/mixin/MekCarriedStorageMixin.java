package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.common.capabilities.energy.item.ItemStackEnergyHandler;
import mekanism.common.capabilities.fluid.item.ItemStackMekanismFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {ItemStackEnergyHandler.class, ItemStackMekanismFluidHandler.class}, remap = false)
abstract class MekCarriedStorageMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private void mekenthalpy$loadCarriedCapacity(CallbackInfo callback) {
        if ((Object) this instanceof ItemStackEnergyHandler handler) {
            MekCarriedParts.scale(handler.getEnergyContainers(null),
                    MekCarriedParts.multiplier(handler.getStack(), MekComponentHost.ENERGY_CUBE));
        } else if ((Object) this instanceof ItemStackMekanismFluidHandler handler) {
            MekCarriedParts.scale(handler.getFluidTanks(null),
                    MekCarriedParts.multiplier(handler.getStack(), MekComponentHost.FLUID_TANK));
        }
    }
}
