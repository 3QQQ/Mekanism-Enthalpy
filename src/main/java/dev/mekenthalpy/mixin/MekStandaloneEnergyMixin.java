package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MekStructureParts;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasicEnergyContainer.class, remap = false)
abstract class MekStandaloneEnergyMixin implements MekComponentHost.OwnedContainer, MekStructureParts.BoundContainer {
    @Unique private TileEntityMekanism mekenthalpy$componentHost;
    @Unique private MekStructureParts mekenthalpy$structureParts;

    @Override
    public void mekenthalpy$setComponentHost(TileEntityMekanism tile) {
        mekenthalpy$componentHost = tile;
    }

    @Override
    public TileEntityMekanism mekenthalpy$componentHost() {
        return mekenthalpy$componentHost;
    }

    @Override
    public void mekenthalpy$bindStructure(MekStructureParts structureParts) {
        mekenthalpy$structureParts = structureParts;
    }

    @Inject(method = "getMaxEnergy", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandCapacity(CallbackInfoReturnable<FloatingLong> callback) {
        if (mekenthalpy$structureParts != null) {
            callback.setReturnValue(mekenthalpy$structureParts.energyCapacity(callback.getReturnValue()));
        } else if (mekenthalpy$componentHost != null) {
            callback.setReturnValue(MekComponentHost.energyCapacity(mekenthalpy$componentHost, callback.getReturnValue()));
        }
    }
}

