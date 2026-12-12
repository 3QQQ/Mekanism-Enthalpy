package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntitySolarGenerator", remap = false)
abstract class MekSolarGeneratorMixin implements MekGeneration.Solar {
    @Shadow protected abstract boolean checkCanSeeSun();
    @Shadow protected abstract FloatingLong getConfiguredMax();
    @Shadow public abstract FloatingLong getProduction();
    @Unique private double mekenthalpy$moonlight;

    @Redirect(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/generators/common/tile/TileEntitySolarGenerator;checkCanSeeSun()Z"))
    private boolean mekenthalpy$sky(@org.spongepowered.asm.mixin.injection.Coerce Object generator) {
        var tile = (TileEntityMekanism) (Object) this;
        mekenthalpy$moonlight = MekGeneration.of(tile).moonlightFraction(tile);
        return checkCanSeeSun() || mekenthalpy$moonlight > 0;
    }

    @Redirect(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/generators/common/tile/TileEntitySolarGenerator;getProduction()Lmekanism/api/math/FloatingLong;"))
    private FloatingLong mekenthalpy$solarPower(@org.spongepowered.asm.mixin.injection.Coerce Object generator) {
        var tile = (TileEntityMekanism) (Object) this;
        var available = mekenthalpy$moonlight > 0 ? getConfiguredMax().multiply(mekenthalpy$moonlight) : getProduction();
        return MekGeneration.of(tile).renewablePower(tile, available);
    }
}
