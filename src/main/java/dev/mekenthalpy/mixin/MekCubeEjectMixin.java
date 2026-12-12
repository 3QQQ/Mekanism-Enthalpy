package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.TileEntityEnergyCube;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = TileEntityEnergyCube.class, targets = "com.jerry.mekanism_extras.common.tile.ExtraTileEntityEnergyCube", remap = false)
abstract class MekCubeEjectMixin {
    // The ejector has its own limit, independent of the energy container's internal rate.
    @Inject(method = "lambda$new$0", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$coilOutput(CallbackInfoReturnable<FloatingLong> callback) {
        callback.setReturnValue(MekComponentHost.outputRate((TileEntityMekanism) (Object) this, callback.getReturnValue()));
    }
}
