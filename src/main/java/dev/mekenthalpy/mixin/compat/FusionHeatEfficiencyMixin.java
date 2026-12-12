package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import dev.mekenthalpy.upgrade.MultiblockUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.lib.multiblock.MultiblockData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.content.fusion.FusionReactorMultiblockData",
        "com.jerry.genextras.common.content.naquadah.NaquadahReactorMultiblockData",
        "igentuman.bfr.common.content.fusion.BFReactorMultiblockData"}, remap = false)
abstract class FusionHeatEfficiencyMixin implements MultiblockGeneratorSupport.Heat {
    @WrapOperation(method = "transferHeat", at = @At(value = "INVOKE",
            target = "Lmekanism/api/energy/IEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"))
    private long mekenthalpy$recoverCasingHeat(IEnergyContainer buffer, long nativeYield, Action action, AutomationType automation,
            Operation<Long> original, @Local(name = "caseAirHeat") double casingHeat) {
        var stats = MultiblockUpgrades.activeStats((MultiblockData) (Object) this);
        return original.call(buffer, stats == null ? nativeYield : stats.efficientHeatYield(nativeYield, casingHeat), action, automation);
    }
}
