package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MekStructureParts;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.VariableCapacityEnergyContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VariableCapacityEnergyContainer.class, remap = false)
abstract class MekStructureEnergyMixin implements MekStructureParts.BoundContainer, MekCarriedParts.Storage {
    @Unique private double mekenthalpy$itemMultiplier;

    @Override
    public void mekenthalpy$setItemMultiplier(double multiplier) {
        mekenthalpy$itemMultiplier = multiplier;
    }

    @Unique private MekStructureParts mekenthalpy$structure;

    @Override
    public void mekenthalpy$bindStructure(MekStructureParts parts) {
        mekenthalpy$structure = parts;
    }

    @Inject(method = "getMaxEnergy", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandStructureCapacity(CallbackInfoReturnable<FloatingLong> callback) {
        if (mekenthalpy$itemMultiplier > 1) {
            callback.setReturnValue(callback.getReturnValue().multiply(mekenthalpy$itemMultiplier));
        } else if (mekenthalpy$structure != null) {
            callback.setReturnValue(mekenthalpy$structure.energyCapacity(callback.getReturnValue()));
        } else if ((Object) this instanceof MekComponentHost.OwnedContainer owned && owned.mekenthalpy$componentHost() != null) {
            callback.setReturnValue(MekComponentHost.energyCapacity(owned.mekenthalpy$componentHost(), callback.getReturnValue()));
        }
    }
}

