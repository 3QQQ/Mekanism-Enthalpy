package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.ExternalMachineBatch;
import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "org.cloudea.mekanismstackprocessor.StackProcessorUtil", remap = false)
abstract class StackProcessorMixin {
    @Shadow public static int getMachineMultiplier() {
        throw new AssertionError("Mixin shadow not applied");
    }

    @Inject(method = "applyMachineBatch", at = @At("RETURN"), require = 0)
    private static void mekenthalpy$markStackProcessorBatch(CachedRecipe<?> cache, CallbackInfo callback) {
        if (cache instanceof ExternalMachineBatch batch && getMachineMultiplier() > 1) {
            batch.mekenthalpy$markExternalBatch();
        }
    }
}
