package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntityWindGenerator", remap = false)
abstract class MekWindGeneratorMixin implements MekGeneration.Wind {
    @ModifyArg(method = "onUpdateServer", at = @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(Lmekanism/api/math/FloatingLong;Lmekanism/api/Action;Lmekanism/api/AutomationType;)Lmekanism/api/math/FloatingLong;"), index = 0)
    private FloatingLong mekenthalpy$wind(FloatingLong offered) {
        var tile = (TileEntityMekanism) (Object) this;
        return MekGeneration.of(tile).renewablePower(tile, offered);
    }

    @Inject(method = "getCurrentMultiplier", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$showAdjustedWind(CallbackInfoReturnable<FloatingLong> callback) {
        var tile = (TileEntityMekanism) (Object) this;
        if (tile.getLevel() != null && !tile.getLevel().isClientSide) {
            var settings = MekGeneration.of(tile);
            if (settings.renewable() || settings.throttle()) {
                callback.setReturnValue(settings.renewablePower(tile, callback.getReturnValue()));
            }
        }
    }
}
