package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeSealableSlot;
import java.util.Arrays;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TileEntityFactory.class, remap = false)
abstract class NativeFactoryMixin {
    @WrapOperation(
            method = "getInitialEnergyContainers",
            at = @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/MachineEnergyContainer;input(Lmekanism/common/tile/base/TileEntityMekanism;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/MachineEnergyContainer;")
    )
    private MachineEnergyContainer<?> mekenthalpy$createFactoryBuffer(TileEntityMekanism tile, IContentsListener listener,
                                                                     Operation<MachineEnergyContainer<?>> original) {
        return MekanismMachineSupport.isNativeFactory(tile)
                ? new AugmentableMachineEnergy<>(tile, listener) : original.call(tile, listener);
    }

    @ModifyExpressionValue(method = "sortInventory", at = @At(value = "FIELD",
            target = "Lmekanism/common/tile/factory/TileEntityFactory;processInfoSlots:[Lmekanism/common/tile/factory/TileEntityFactory$ProcessInfo;"))
    private TileEntityFactory.ProcessInfo[] mekenthalpy$sortOnlyOpenInputs(TileEntityFactory.ProcessInfo[] processes) {
        for (var process : processes) {
            if (NativeSealableSlot.sealed(process.inputSlot(), process.inputSlot().getStack())) {
                return Arrays.stream(processes).filter(info -> !NativeSealableSlot.sealed(info.inputSlot(), info.inputSlot().getStack()))
                        .toArray(TileEntityFactory.ProcessInfo[]::new);
            }
        }
        return processes;
    }
}
