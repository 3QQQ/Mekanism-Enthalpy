package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Shadow;
import mekanism.common.inventory.container.sync.ISyncableData;
import mekanism.common.inventory.container.sync.SyncableFloatingLong;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntityGenerator", remap = false)
abstract class MekGeneratorExportMixin implements MekGeneration.Host {
    @Shadow private FloatingLong maxOutput;

    @Inject(method = "getMaxOutput", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$export(CallbackInfoReturnable<FloatingLong> callback) {
        if (MekGeneration.of((TileEntityMekanism) (Object) this).output()) {
            callback.setReturnValue(callback.getReturnValue().multiply(2));
        }
    }

    @Inject(method = "syncableMaxOutput", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$syncRawOutput(CallbackInfoReturnable<ISyncableData> callback) {
        // The getter applies the export augment and the client's component inventory is already tracked.
        if (dev.mekenthalpy.integration.thermal.MachineParts.get((TileEntityMekanism) (Object) this) != null) {
            callback.setReturnValue(SyncableFloatingLong.create(() -> maxOutput, value -> maxOutput = value));
        }
    }
}
