package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.chemical.merged.MergedChemicalTank;
import mekanism.common.capabilities.merged.MergedTankContentsHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MergedTankContentsHandler.class, remap = false)
abstract class MekCarriedChemicalMixin {
    @Shadow protected MergedChemicalTank mergedTank;

    @Inject(method = "load", at = @At("HEAD"))
    private void mekenthalpy$loadCarriedCapacity(CallbackInfo callback) {
        var handler = (MergedTankContentsHandler<?>) (Object) this;
        double multiplier = MekCarriedParts.multiplier(handler.getStack(), MekComponentHost.CHEMICAL_TANK);
        MekCarriedParts.scale(mergedTank.getAllTanks(), multiplier);
        if (handler instanceof mekanism.common.capabilities.merged.GaugeDropperContentsHandler dropper) {
            MekCarriedParts.scale(dropper.getFluidTanks(null), multiplier);
        }
    }
}
