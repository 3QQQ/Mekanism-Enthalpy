package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasicChemicalTank.class, remap = false)
abstract class MekChemicalHoldingMixin implements MekComponentHost.OwnedContainer, MekComponentHost.NativeCapacity {
    @Shadow @Final private long capacity;

    @Override
    public long mekenthalpy$baseCapacity() {
        return capacity;
    }

    @Unique private TileEntityMekanism mekenthalpy$componentHost;

    @Override
    public void mekenthalpy$setComponentHost(TileEntityMekanism tile) {
        mekenthalpy$componentHost = tile;
    }

    @Override
    public TileEntityMekanism mekenthalpy$componentHost() {
        return mekenthalpy$componentHost;
    }

    @Inject(method = "getCapacity", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandCapacity(CallbackInfoReturnable<Long> callback) {
        if (mekenthalpy$componentHost != null) {
            callback.setReturnValue(MekComponentHost.longCapacity(mekenthalpy$componentHost, callback.getReturnValue()));
        }
    }
}

