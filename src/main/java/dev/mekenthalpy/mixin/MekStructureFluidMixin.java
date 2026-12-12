package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MekStructureParts;
import java.util.function.IntSupplier;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = VariableCapacityFluidTank.class, remap = false)
abstract class MekStructureFluidMixin implements MekStructureParts.BoundContainer, MekComponentHost.NativeCapacity, MekCarriedParts.Storage {
    @Unique private double mekenthalpy$itemMultiplier;

    @Override
    public void mekenthalpy$setItemMultiplier(double multiplier) {
        mekenthalpy$itemMultiplier = multiplier;
    }

    @Shadow @Final private IntSupplier capacity;
    @Unique private MekStructureParts mekenthalpy$structure;

    @Override
    public void mekenthalpy$bindStructure(MekStructureParts parts) {
        mekenthalpy$structure = parts;
    }

    @Override
    public long mekenthalpy$baseCapacity() {
        return capacity.getAsInt();
    }

    @Inject(method = "getCapacity", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandStructureCapacity(CallbackInfoReturnable<Integer> callback) {
        if (mekenthalpy$itemMultiplier > 1) {
            callback.setReturnValue((int) Math.min(Integer.MAX_VALUE, callback.getReturnValue() * mekenthalpy$itemMultiplier));
        } else if (mekenthalpy$structure != null) {
            callback.setReturnValue(mekenthalpy$structure.fluidCapacity(callback.getReturnValue()));
        } else if ((Object) this instanceof MekComponentHost.OwnedContainer owned && owned.mekenthalpy$componentHost() != null) {
            callback.setReturnValue(MekComponentHost.fluidCapacity(owned.mekenthalpy$componentHost(), callback.getReturnValue()));
        }
    }
}

