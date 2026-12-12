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
@Mixin(targets = "mekanism.generators.common.tile.TileEntityBioGenerator", remap = false)
abstract class MekBioGeneratorMixin implements MekGeneration.Bio {
    @ModifyArg(method = "onUpdateServer", at = @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(Lmekanism/api/math/FloatingLong;Lmekanism/api/Action;Lmekanism/api/AutomationType;)Lmekanism/api/math/FloatingLong;"), index = 0, require = 2)
    private FloatingLong mekenthalpy$fuelYield(FloatingLong offered) {
        // Simulation and execution use the same proposed yield. MEK consumes one mB only if the whole payment fits.
        return MekGeneration.of((TileEntityMekanism) (Object) this).bio(offered);
    }

    @Inject(method = "getProductionRate", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$displayYield(CallbackInfoReturnable<FloatingLong> callback) {
        callback.setReturnValue(MekGeneration.of((TileEntityMekanism) (Object) this).bio(callback.getReturnValue()));
    }
}
