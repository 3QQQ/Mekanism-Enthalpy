package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityCombiner;
import mekanism.common.tile.prefab.TileEntityElectricMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {TileEntityElectricMachine.class, TileEntityCombiner.class}, remap = false)
abstract class ElectricMachineMixin {
    @WrapOperation(
            method = "getInitialEnergyContainers",
            at = @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/MachineEnergyContainer;input(Lmekanism/common/tile/base/TileEntityMekanism;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/MachineEnergyContainer;")
    )
    private MachineEnergyContainer<?> mekenthalpy$createProcessingBuffer(TileEntityMekanism tile, IContentsListener listener,
                                                                     Operation<MachineEnergyContainer<?>> original) {
        return MekanismMachineSupport.isNativeItemProcessor(tile) || MekanismMachineSupport.isAddonProcessingMachine(tile)
                ? new AugmentableMachineEnergy<>(tile, listener) : original.call(tile, listener);
    }
}
