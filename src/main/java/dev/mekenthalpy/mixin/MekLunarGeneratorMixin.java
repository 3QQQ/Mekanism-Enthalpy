package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "fr.iglee42.emgenerators.tile.TileEntityLunarGenerator", remap = false)
abstract class MekLunarGeneratorMixin implements MekGeneration.Lunar {
    @Shadow public abstract FloatingLong getProduction();

    @Redirect(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lfr/iglee42/emgenerators/tile/TileEntityLunarGenerator;getProduction()Lmekanism/api/math/FloatingLong;"))
    private FloatingLong mekenthalpy$lunarPower(@org.spongepowered.asm.mixin.injection.Coerce Object generator) {
        var tile = (TileEntityMekanism) (Object) this;
        return MekGeneration.of(tile).renewablePower(tile, getProduction());
    }
}
