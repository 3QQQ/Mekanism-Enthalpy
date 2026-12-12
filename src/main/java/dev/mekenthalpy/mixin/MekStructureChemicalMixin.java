package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MekStructureParts;
import java.util.function.LongSupplier;
import mekanism.common.capabilities.chemical.variable.VariableCapacityChemicalTank;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VariableCapacityChemicalTank.class, remap = false)
abstract class MekStructureChemicalMixin implements MekStructureParts.BoundContainer, MekComponentHost.NativeCapacity, MekCarriedParts.Storage {
    @Unique private double mekenthalpy$itemMultiplier;

    @Override
    public void mekenthalpy$setItemMultiplier(double multiplier) {
        mekenthalpy$itemMultiplier = multiplier;
    }

    @Shadow @Final private LongSupplier capacity;
    @Unique private MekStructureParts mekenthalpy$structure;

    @Override
    public void mekenthalpy$bindStructure(MekStructureParts parts) {
        mekenthalpy$structure = parts;
    }

    @Override
    public long mekenthalpy$baseCapacity() {
        return capacity.getAsLong();
    }

    @Inject(method = "getCapacity", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandStructureCapacity(CallbackInfoReturnable<Long> callback) {
        if (mekenthalpy$itemMultiplier > 1) {
            callback.setReturnValue((long) Math.min(Long.MAX_VALUE, callback.getReturnValue() * mekenthalpy$itemMultiplier));
        } else if (mekenthalpy$structure != null) {
            callback.setReturnValue(mekenthalpy$structure.gasCapacity(callback.getReturnValue()));
        } else if ((Object) this instanceof MekComponentHost.OwnedContainer owned && owned.mekenthalpy$componentHost() != null) {
            callback.setReturnValue(MekComponentHost.longCapacity(owned.mekenthalpy$componentHost(), callback.getReturnValue()));
        }
    }
}

