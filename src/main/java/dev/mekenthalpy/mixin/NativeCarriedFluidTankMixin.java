package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import dev.mekenthalpy.item.Holding;
import mekanism.common.attachments.containers.ComponentBackedContainer;
import mekanism.common.attachments.containers.fluid.AttachedFluids;
import mekanism.common.attachments.containers.fluid.ComponentBackedFluidTank;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ComponentBackedFluidTank.class, remap = false)
abstract class NativeCarriedFluidTankMixin extends ComponentBackedContainer<FluidStack, AttachedFluids> {
    protected NativeCarriedFluidTankMixin(ItemStack attachedTo, int containerIndex) {
        super(attachedTo, containerIndex);
    }

    @ModifyReturnValue(method = "getCapacity", at = @At("RETURN"))
    private int mekenthalpy$holdingCapacity(int capacity) {
        if (mekenthalpy$isNativeTank()) {
            return NativeTankCapacity.carried(attachedTo, capacity);
        }
        return attachedTo.is(Holding.NATIVE_EQUIPMENT) ? Holding.capacity(attachedTo, capacity) : capacity;
    }

    @ModifyExpressionValue(method = "setStackSize(Lmekanism/common/attachments/containers/fluid/AttachedFluids;Lnet/neoforged/neoforge/fluids/FluidStack;ILmekanism/api/Action;)I",
            at = @At(value = "INVOKE", target = "Lmekanism/common/attachments/containers/fluid/ComponentBackedFluidTank;getCapacity()I"))
    private int mekenthalpy$preserveExcessWhileDraining(int capacity, AttachedFluids data, FluidStack stored) {
        return mekenthalpy$isNativeTank() || attachedTo.is(Holding.NATIVE_EQUIPMENT) ? Math.max(capacity, stored.getAmount()) : capacity;
    }

    @Unique
    private boolean mekenthalpy$isNativeTank() {
        return NativeStorageHolding.kind(attachedTo.getItem()) == NativeStorageHolding.Kind.FLUID;
    }
}
