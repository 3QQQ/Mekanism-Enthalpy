package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "fr.iglee42.emgenerators.tile.TileEntityLunarGenerator", remap = false)
abstract class LunarGenerationMixin implements NativeGenerator.Lunar {
    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lfr/iglee42/emgenerators/tile/TileEntityLunarGenerator;getProduction()J"))
    private long mekenthalpy$boostLunarOutput(long nativeRate) {
        var tile = (TileEntityMekanism) (Object) this;
        return nativeRate > 0 && MachineUpgrades.hasInstalledParts(tile)
                ? MachineUpgrades.stats(tile).renewableGeneration(nativeRate) : nativeRate;
    }
}
