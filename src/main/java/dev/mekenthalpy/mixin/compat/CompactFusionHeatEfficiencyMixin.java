package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.nanaios.CompactMekanismMachinesPlus.common.tile.TileEntityCompactFusionReactor", remap = false)
abstract class CompactFusionHeatEfficiencyMixin implements NativeGenerator.ThermalConversion {
    @WrapOperation(method = "transferHeat", at = @At(value = "INVOKE",
            target = "Lmekanism/api/energy/IEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"))
    private long mekenthalpy$recoverCasingHeat(IEnergyContainer buffer, long nativeYield, Action action, AutomationType automation,
            Operation<Long> original, @Local(name = "caseAirHeat") double casingHeat) {
        var stats = MachineUpgrades.stats((TileEntityMekanism) (Object) this);
        return original.call(buffer, stats.efficientHeatYield(nativeYield, casingHeat), action, automation);
    }
}
