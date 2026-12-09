package dev.mekenthalpy.mixin;

import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.inventory.ISidedItemHandler;
import mekanism.common.capabilities.proxy.ProxyItemHandler;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ProxyItemHandler.class, remap = false)
abstract class InboundItemFilterMixin {
    @Shadow @Final private ISidedItemHandler inventory;

    @Inject(method = "insertItem", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$filterInsertion(int slot, ItemStack stack, boolean simulate, CallbackInfoReturnable<ItemStack> result) {
        if (!stack.isEmpty() && inventory instanceof BlockEntity tile && !MachineUpgrades.admitsItemInput(tile, stack)) {
            result.setReturnValue(stack);
        }
    }

    @Inject(method = "isItemValid", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$filterValidity(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (!stack.isEmpty() && inventory instanceof BlockEntity tile && !MachineUpgrades.admitsItemInput(tile, stack)) {
            result.setReturnValue(false);
        }
    }
}
