package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntityHeatGenerator", remap = false)
abstract class MekHeatGeneratorMixin implements MekGeneration.Heat {
    @ModifyArg(method = "simulate", at = @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(Lmekanism/api/math/FloatingLong;Lmekanism/api/Action;Lmekanism/api/AutomationType;)Lmekanism/api/math/FloatingLong;"), index = 0)
    private FloatingLong mekenthalpy$efficiency(FloatingLong offered) {
        var tile = (TileEntityMekanism) (Object) this;
        if (offered.isZero() || !MekGeneration.of(tile).efficient()) {
            return offered;
        }
        double released = (tile.getTotalTemperature() - tile.getAmbientTemperature(net.minecraft.core.Direction.UP)) / 2;
        return released > 0 ? offered.multiply(1.25).min(FloatingLong.create(released)).max(offered) : offered;
    }
}
