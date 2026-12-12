package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"jp.example.mekanismgizmo.block.WindFusionBlockEntity", "jp.example.mekanismgizmo.block.HeatFusionBlockEntity"}, remap = false)
abstract class GizmoGeneratorMixin implements NativeGenerator.OutputLimit {
    @Override
    @Invoker(value = "getMaxOutput", remap = false)
    public abstract long mekenthalpy$maxOutput();

    @ModifyReturnValue(method = "getMaxOutput", at = @At("RETURN"))
    private long mekenthalpy$boostOutput(long nativeRate) {
        return MachineUpgrades.generatorExportRate((TileEntityMekanism) (Object) this, nativeRate);
    }
}
