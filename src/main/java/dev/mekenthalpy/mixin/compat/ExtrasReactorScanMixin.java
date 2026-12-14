package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.ExtrasGenerators;
import java.util.Map;
import mekanism.common.lib.MekAnnotationScanner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MekAnnotationScanner.class, remap = false)
abstract class ExtrasReactorScanMixin {
    // Reflecting any field of this disabled reactor also resolves ReactorInventorySlot. An error there
    // otherwise aborts SyncMapper before it publishes any of the other machines' field mappings.
    @Inject(method = "getClassForName", at = @At("HEAD"), cancellable = true)
    private static void mekenthalpy$skipUnavailableReactor(Map<String, Class<?>> classes, String name,
            CallbackInfoReturnable<Class<?>> callback) {
        if (name.equals("com.jerry.genextras.common.content.naquadah.NaquadahReactorMultiblockData")
                && ExtrasGenerators.missing()) {
            callback.setReturnValue(null);
        }
    }
}
