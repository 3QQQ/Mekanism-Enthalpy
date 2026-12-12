package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.EnergyCubeEnergyContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = EnergyCubeEnergyContainer.class, targets = "com.jerry.mekanism_extras.common.capabilities.energy.ExtraEnergyCubeEnergyContainer", remap = false)
abstract class MekCubeRateMixin {
    @Inject(method = "getRate", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$coilRate(mekanism.api.AutomationType automation, CallbackInfoReturnable<FloatingLong> callback) {
        if (automation == mekanism.api.AutomationType.INTERNAL && (Object) this instanceof MekComponentHost.OwnedContainer owned) {
            callback.setReturnValue(MekComponentHost.outputRate(owned.mekenthalpy$componentHost(), callback.getReturnValue()));
        }
    }
}
