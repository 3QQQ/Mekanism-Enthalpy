package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.attachments.containers.item.ComponentBackedBinInventorySlot;
import mekanism.common.attachments.containers.item.ComponentBackedInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = ComponentBackedBinInventorySlot.class, targets = "com.jerry.mekextras.common.attachments.containers.item.ExtraComponentBackedBinInventorySlot", remap = false)
abstract class NativeCarriedBinMixin extends ComponentBackedInventorySlot {
    @Unique private NativeBinStorage.Tier mekenthalpy$tier;

    protected NativeCarriedBinMixin(ItemStack owner, int slot, BiPredicate<ItemStack, AutomationType> extract,
          BiPredicate<ItemStack, AutomationType> insert, Predicate<ItemStack> valid) {
        super(owner, slot, extract, insert, valid);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$useItemTier(ItemStack bin, int index, @Coerce Object tier, CallbackInfo callback) {
        if (NativeStorageHolding.kind(bin.getItem()) == NativeStorageHolding.Kind.BIN) mekenthalpy$tier = (NativeBinStorage.Tier) tier;
    }

    @Override
    public int getLimit(ItemStack stack) {
        return mekenthalpy$tier == null ? super.getLimit(stack) : NativeBinStorage.carried(attachedTo, mekenthalpy$tier.getStorage());
    }

    @Override
    public int growStack(int delta, Action action) {
        if (mekenthalpy$tier != null && delta > 0) delta = Math.min(delta, Math.max(0, getLimit(getStack()) - getCount()));
        return super.growStack(delta, action);
    }

    @Inject(method = "setStackSize", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$retainExcess(AttachedItems attached, ItemStack current, int requested, Action action, CallbackInfoReturnable<Integer> callback) {
        if (mekenthalpy$tier == null) return;
        int retained = Math.min(requested, current.getCount());
        if (retained > getLimit(current)) {
            if (action.execute() && retained < current.getCount()) setContents(attached, current.copyWithCount(retained));
            callback.setReturnValue(retained);
        }
    }
}
