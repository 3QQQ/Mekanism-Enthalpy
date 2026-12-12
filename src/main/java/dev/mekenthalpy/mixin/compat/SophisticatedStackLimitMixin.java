package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem", remap = false)
abstract class SophisticatedStackLimitMixin {
    @ModifyReturnValue(method = "getInventorySlotLimit(Lnet/p3pp3rf1y/sophisticatedcore/api/IStorageWrapper;D)I", at = @At("RETURN"))
    private static int mekenthalpy$applyHolding(int nativeLimit, IStorageWrapper storage) {
        return storage instanceof SophisticatedHolding.SlotCapacity wrapper
                ? Holding.capacity(wrapper.mekenthalpy$holding(), nativeLimit) : nativeLimit;
    }
}
