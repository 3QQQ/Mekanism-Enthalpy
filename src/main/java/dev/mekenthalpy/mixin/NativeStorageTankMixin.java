package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.chemical.IChemicalTankHolder;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.tile.TileEntityChemicalTank;
import mekanism.common.tile.TileEntityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = {TileEntityFluidTank.class, TileEntityChemicalTank.class}, targets = {"com.jerry.mekextras.common.tile.TileEntityExtraFluidTank",
        "com.jerry.mekextras.common.tile.TileEntityExtraChemicalTank"}, remap = false)
abstract class NativeStorageTankMixin {
    @Unique private NativeTankCapacity mekenthalpy$capacity;

    @Inject(method = "getInitialFluidTanks", at = @At("RETURN"), require = 0)
    private void mekenthalpy$bindFluid(IContentsListener listener, CallbackInfoReturnable<IFluidTankHolder> callback) {
        var holder = callback.getReturnValue();
        if (holder != null) mekenthalpy$capacity = NativeTankCapacity.bind((TileEntityMekanism) (Object) this, NativeStorageHolding.Kind.FLUID, holder.getTanks(null));
    }

    @Inject(method = "getInitialChemicalTanks", at = @At("RETURN"), require = 0)
    private void mekenthalpy$bindChemical(IContentsListener listener, CallbackInfoReturnable<IChemicalTankHolder> callback) {
        var holder = callback.getReturnValue();
        if (holder != null) mekenthalpy$capacity = NativeTankCapacity.bind((TileEntityMekanism) (Object) this, NativeStorageHolding.Kind.CHEMICAL, holder.getTanks(null));
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/common/util/MekanismUtils;getScale(FLmekanism/api/fluid/IExtendedFluidTank;)F"), require = 0)
    private float mekenthalpy$clampFluidRenderScale(float scale) {
        return Math.min(1, scale);
    }

    @ModifyReturnValue(method = "getRedstoneLevel", at = @At("RETURN"))
    private int mekenthalpy$clampComparator(int power) {
        return Math.min(15, power);
    }

    @Inject(method = "addContainerTrackers", at = @At("HEAD"))
    private void mekenthalpy$trackHoldingCapacity(MekanismContainer container, CallbackInfo callback) {
        if (mekenthalpy$capacity != null) mekenthalpy$capacity.track(container);
    }
}
