package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntityHeatGenerator",
        "com.jerry.meklg.common.tile.generator.TileEntityLargeHeatGenerator"}, remap = false)
abstract class HeatGeneratorEfficiencyMixin implements NativeGenerator.Heat {
    @WrapOperation(method = "simulate", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"))
    private long mekenthalpy$improveHeatConversion(BasicEnergyContainer buffer, long nativeYield, Action action, AutomationType automation,
            Operation<Long> original, @Local(name = "heatLost") double heatLost) {
        long generated = MachineUpgrades.heatGeneratorYield((TileEntityMekanism) (Object) this, nativeYield, heatLost);
        return original.call(buffer, generated, action, automation);
    }
}
