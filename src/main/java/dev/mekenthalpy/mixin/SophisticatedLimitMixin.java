package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem", remap = false)
abstract class SophisticatedLimitMixin {
    @Inject(method = "getInventorySlotLimit(Lnet/p3pp3rf1y/sophisticatedcore/api/IStorageWrapper;D)I",
            at = @At("RETURN"), cancellable = true)
    private static void mekenthalpy$includingStackUpgrades(@Coerce Object storage, double skipped, CallbackInfoReturnable<Integer> callback) {
        if (storage instanceof HoldingSupport.Slots supported) {
            int holding = supported.mekenthalpy$slotHolding();
            if (skipped == 1 && storage instanceof HoldingSupport.Cache cache) {
                cache.mekenthalpy$rememberLimit(callback.getReturnValueI(), holding);
            }
            if (holding > 0) {
                callback.setReturnValue(HoldingSupport.scale(callback.getReturnValueI(), holding));
            }
        }
    }
}
