package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.ExternalMachineBatch;
import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = CachedRecipe.class, remap = false)
abstract class NativeRecipeBatchStateMixin implements ExternalMachineBatch {
    @Unique private boolean mekenthalpy$externalBatch;

    @Override
    public void mekenthalpy$markExternalBatch() {
        mekenthalpy$externalBatch = true;
    }

    @Override
    public boolean mekenthalpy$hasExternalBatch() {
        return mekenthalpy$externalBatch;
    }
}
