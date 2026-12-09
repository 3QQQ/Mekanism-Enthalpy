package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.BinInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = BinInventorySlot.class, targets = "com.jerry.mekextras.common.inventory.slot.ExtraBinInventorySlot", remap = false)
abstract class NativeBinSlotMixin extends BasicInventorySlot implements NativeBinStorage.Slot {
    @Unique private NativeBinStorage mekenthalpy$storage;

    protected NativeBinSlotMixin(Predicate<ItemStack> extract, Predicate<ItemStack> insert, Predicate<ItemStack> valid,
          IContentsListener listener, int x, int y) {
        super(extract, insert, valid, listener, x, y);
    }

    @Override public void mekenthalpy$bind(NativeBinStorage storage) { mekenthalpy$storage = storage; }
    @Override public int mekenthalpy$baseLimit() { return super.getLimit(ItemStack.EMPTY); }

    @Override
    public int getLimit(ItemStack stack) {
        return mekenthalpy$storage == null ? super.getLimit(stack) : mekenthalpy$storage.capacity();
    }

    @Override
    public int growStack(int delta, Action action) {
        if (mekenthalpy$storage != null && delta > 0) delta = Math.min(delta, Math.max(0, getLimit(getStack()) - getCount()));
        return super.growStack(delta, action);
    }

    @Inject(method = "setStackSize", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$retainExcess(int requested, Action action, CallbackInfoReturnable<Integer> callback) {
        if (mekenthalpy$storage == null) return;
        int retained = Math.min(requested, getCount());
        if (retained > getLimit(getStack())) {
            if (action.execute() && retained < getCount()) setStackUnchecked(getStack().copyWithCount(retained));
            callback.setReturnValue(retained);
        }
    }
}
