package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.pocky.solarpanels.tiles.panels.AbstractSolarPanel", remap = false)
abstract class MoreSolarPanelsMixin implements MekGeneration.Host, MekGeneration.Solar {
    @Shadow protected abstract FloatingLong getConfiguredMax();

    @Inject(method = "checkCanSeeSun", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$moonlight(CallbackInfoReturnable<Boolean> result) {
        var tile = (TileEntityMekanism) (Object) this;
        if (!result.getReturnValueZ() && MekGeneration.of(tile).moonlightFraction(tile) > 0) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "getProduction", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$yield(CallbackInfoReturnable<FloatingLong> result) {
        var tile = (TileEntityMekanism) (Object) this;
        var profile = MekGeneration.of(tile);
        double moon = profile.moonlightFraction(tile);
        var available = moon > 0 ? getConfiguredMax().multiply(moon) : result.getReturnValue();
        if (moon > 0 || profile.renewable() || profile.throttle()) {
            result.setReturnValue(profile.renewablePower(tile, available));
        }
    }

    @Inject(method = "getMaxOutput", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$export(CallbackInfoReturnable<FloatingLong> result) {
        var tile = (TileEntityMekanism) (Object) this;
        if (tile.getLevel() != null && !tile.getLevel().isClientSide && MekGeneration.of(tile).output()) {
            result.setReturnValue(result.getReturnValue().multiply(2));
        }
    }
}
