package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.NativeSealableSlot;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasicInventorySlot.class, remap = false)
abstract class NativeSealSlotMixin implements NativeSealableSlot {
    @Shadow
    protected ItemStack current;

    @Unique
    private boolean mekenthalpy$supportsSeal;

    @Override
    public void mekenthalpy$enableSeal() {
        mekenthalpy$supportsSeal = true;
    }

    @Override
    public boolean mekenthalpy$supportsSeal() {
        return mekenthalpy$supportsSeal;
    }

    @Inject(method = "isItemValidForInsertion", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$permitOnlyManualSeals(ItemStack stack, AutomationType source, CallbackInfoReturnable<Boolean> callback) {
        if (!mekenthalpy$supportsSeal) {
            return;
        }
        if (NativeSealableSlot.isSeal(stack)) {
            callback.setReturnValue(source == AutomationType.MANUAL && current.isEmpty());
        } else if (NativeSealableSlot.isSeal(current)) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = "extractItem", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$keepSealInSlot(int amount, Action action, AutomationType source, CallbackInfoReturnable<ItemStack> callback) {
        if (mekenthalpy$supportsSeal && source != AutomationType.MANUAL && NativeSealableSlot.isSeal(current)) {
            callback.setReturnValue(ItemStack.EMPTY);
        }
    }
}
