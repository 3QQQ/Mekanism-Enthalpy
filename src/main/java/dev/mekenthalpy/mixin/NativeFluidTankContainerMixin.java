package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import mekanism.api.Action;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.fluid.FluidTankFluidTank;
import mekanism.common.inventory.container.MekanismContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(value = FluidTankFluidTank.class, targets = "com.jerry.mekextras.common.capabilities.fluid.ExtraFluidTankFluidTank", remap = false)
abstract class NativeFluidTankContainerMixin extends BasicFluidTank implements NativeTankCapacity.Container, NativeStorageHolding.FluidCapacityTracker {
    @Unique private NativeTankCapacity mekenthalpy$capacity;

    protected NativeFluidTankContainerMixin() {
        super(1, (stack, automation) -> true, (stack, automation) -> true, stack -> true, null);
    }

    @Override
    public int getCapacity() {
        return mekenthalpy$capacity == null ? super.getCapacity() : (int) mekenthalpy$capacity.get();
    }

    @Override
    public long mekenthalpy$baseCapacity() {
        return super.getCapacity();
    }

    @Override
    public void mekenthalpy$setCapacity(NativeTankCapacity capacity) {
        mekenthalpy$capacity = capacity;
    }

    @Override
    public void trackHoldingCapacity(MekanismContainer container) {
        if (mekenthalpy$capacity != null) mekenthalpy$capacity.track(container);
    }

    @WrapMethod(method = "setStackSize")
    private int mekenthalpy$preserveExcessWhileDraining(int amount, Action action, Operation<Integer> original) {
        if (mekenthalpy$capacity != null && !isEmpty()) {
            int capacity = getCapacity();
            int stored = getFluidAmount();
            if (amount > capacity && (stored > capacity || mekenthalpy$capacity.onClient())) {
                int retained = mekenthalpy$capacity.onClient() ? amount : Math.min(amount, stored);
                if (action.execute() && retained != stored) {
                    setStackUnchecked(getFluid().copyWithAmount(retained));
                }
                return retained;
            }
        }
        return original.call(amount, action);
    }
}
