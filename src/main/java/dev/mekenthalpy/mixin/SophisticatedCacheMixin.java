package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {"net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper",
        "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper"}, remap = false)
abstract class SophisticatedCacheMixin implements HoldingSupport.Cache {
    @Unique private int mekenthalpy$nativeLimit;
    @Unique private int mekenthalpy$computedLevel;

    @Override public void mekenthalpy$rememberLimit(int limit, int level) {
        mekenthalpy$nativeLimit = limit;
        mekenthalpy$computedLevel = level;
    }

    @Inject(method = "getInventoryHandler", at = @At("RETURN"))
    private void mekenthalpy$refreshHolding(CallbackInfoReturnable<Object> callback) {
        // A newly placed block can construct its inventory before setPlacedBy runs.
        if (mekenthalpy$nativeLimit > 0 && (Object) this instanceof HoldingSupport.Slots slots
                && callback.getReturnValue() instanceof HoldingSupport.Limit limit) {
            int level = slots.mekenthalpy$slotHolding();
            if (level != mekenthalpy$computedLevel) {
                mekenthalpy$computedLevel = level;
                limit.setBaseSlotLimit(HoldingSupport.scale(mekenthalpy$nativeLimit, level));
            }
        }
    }
}
