package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class SophisticatedStorageComponentsMixin {
    @Inject(method = {"loadWithComponents", "applyComponents", "setComponents"}, at = @At("RETURN"))
    private void mekenthalpy$readNewStorageHoldings(CallbackInfo ci) {
        if (this instanceof SophisticatedHolding.BlockStorage storage) {
            storage.mekenthalpy$refreshHolding();
        }
    }
}
