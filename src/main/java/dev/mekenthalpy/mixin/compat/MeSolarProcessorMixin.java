package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.MeSingleMachine;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Scale sunlight-dependent production before the native fractional operation calculation. */
@Pseudo
@Mixin(targets = {"mekanism.common.tile.machine.TileEntitySolarNeutronActivator",
        "com.jerry.meklm.common.tile.machine.TileEntityLargeSolarNeutronActivator"}, remap = false)
abstract class MeSolarProcessorMixin {
    @ModifyReturnValue(method = "recalculateProductionRate", at = @At("RETURN"))
    private float mekenthalpy$meSolarRate(float rate) {
        return MeSingleMachine.solarRate((TileEntityMekanism) (Object) this, rate);
    }
}
