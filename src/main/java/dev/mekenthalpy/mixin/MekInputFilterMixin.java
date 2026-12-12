package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import mekanism.api.inventory.ISidedItemHandler;
import mekanism.common.capabilities.proxy.ProxyItemHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ProxyItemHandler.class, remap = false)
abstract class MekInputFilterMixin {
    @Shadow @Final private ISidedItemHandler inventory;

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$filter(int index, ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> callback) {
        if (mekenthalpy$rejects(stack)) {
            callback.setReturnValue(stack);
        }
    }

    @Inject(method = "isItemValid", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$validate(int index, ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (mekenthalpy$rejects(stack)) {
            callback.setReturnValue(false);
        }
    }

    @Unique
    private boolean mekenthalpy$rejects(ItemStack stack) {
        if (!stack.isEmpty() && inventory instanceof BlockEntity block) {
            var parts = MachineParts.get(block);
            return parts != null && !parts.acceptsItem(stack);
        }
        return false;
    }
}
