package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.AugmentableEnergyBuffer;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class NativeEnergyMenuMixin {
    @Inject(method = "addContainerTrackers(Lmekanism/common/inventory/container/MekanismContainer;)V", at = @At("TAIL"))
    private void mekenthalpy$syncEnergyCapacity(MekanismContainer menu, CallbackInfo callback) {
        var host = (TileEntityMekanism) (Object) this;
        for (var buffer : host.getEnergyContainers(null)) {
            if (buffer instanceof AugmentableEnergyBuffer augmented) {
                augmented.trackCapacity(menu);
            }
        }
        if (host instanceof NativeGenerator generator) {
            generator.mekenthalpy$trackOutput(menu);
        }
    }
}
