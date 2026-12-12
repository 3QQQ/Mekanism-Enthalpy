package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"jp.example.mekanismgizmo.block.WindFusionBlockEntity", "jp.example.mekanismgizmo.block.HeatFusionBlockEntity",
        "com.CompactMekanismMachines.common.tile.TileEntityCompactIndustrialTurbine",
        "com.nanaios.CompactMekanismMachinesPlus.common.tile.TileEntityCompactFusionReactor"}, remap = false)
abstract class AddonGeneratorEnergyMixin implements NativeGenerator {
    @WrapOperation(method = "getInitialEnergyContainers", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;output(JLmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/BasicEnergyContainer;"),
            @At(value = "INVOKE", target = "Lmekanism/common/capabilities/energy/MachineEnergyContainer;output(JLmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/BasicEnergyContainer;")
    })
    private BasicEnergyContainer mekenthalpy$expandOutputBuffer(long capacity, IContentsListener listener, Operation<BasicEnergyContainer> original) {
        return AugmentableMachineEnergy.generatorOutput((TileEntityMekanism) (Object) this, capacity, listener);
    }
}
