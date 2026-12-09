package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import mekanism.api.Action;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.chemical.ChemicalTankChemicalTank;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(value = ChemicalTankChemicalTank.class, targets = "com.jerry.mekextras.common.capabilities.chemical.ExtraChemicalTankChemicalTank", remap = false)
abstract class NativeChemicalTankContainerMixin extends BasicChemicalTank implements NativeTankCapacity.Container {
    @Unique private NativeTankCapacity mekenthalpy$capacity;

    protected NativeChemicalTankContainerMixin() {
        super(1, ConstantPredicates.alwaysTrueBi(), ConstantPredicates.alwaysTrueBi(), ConstantPredicates.alwaysTrue(),
                ChemicalAttributeValidator.DEFAULT, null, null);
    }

    @Override
    public long getCapacity() {
        return mekenthalpy$capacity == null ? super.getCapacity() : mekenthalpy$capacity.get();
    }

    @Override
    public long mekenthalpy$baseCapacity() {
        return super.getCapacity();
    }

    @Override
    public void mekenthalpy$setCapacity(NativeTankCapacity capacity) {
        mekenthalpy$capacity = capacity;
    }

    @WrapMethod(method = "setStackSize")
    private long mekenthalpy$preserveExcessWhileDraining(long amount, Action action, Operation<Long> original) {
        if (mekenthalpy$capacity != null && !isEmpty()) {
            long cap = getCapacity();
            long stored = getStored();
            if (amount > cap && (stored > cap || mekenthalpy$capacity.onClient())) {
                long retained = mekenthalpy$capacity.onClient() ? amount : Math.min(amount, stored);
                if (action.execute() && retained != stored) setStackUnchecked(getStack().copyWithAmount(retained));
                return retained;
            }
        }
        return original.call(amount, action);
    }
}
