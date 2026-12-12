package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "jp.example.mekanismgizmo.block.WindFusionBlockEntity", remap = false)
abstract class GizmoWindGeneratorMixin implements NativeGenerator.BoostableRenewable {
    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/api/math/MathUtils;multiplyClamped(JJ)J"))
    private long mekenthalpy$boostFusedWind(long nativeProduction) {
        var tile = (TileEntityMekanism) (Object) this;
        return nativeProduction > 0 && MachineUpgrades.hasInstalledParts(tile)
                ? MachineUpgrades.stats(tile).renewableGeneration(nativeProduction) : nativeProduction;
    }
}
