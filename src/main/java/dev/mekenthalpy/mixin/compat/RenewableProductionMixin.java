package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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
@Mixin(targets = {"mekanism.generators.common.tile.TileEntitySolarGenerator", "mekanism.generators.common.tile.TileEntityWindGenerator",
        "fr.iglee42.emgenerators.tile.TileEntityLunarGenerator", "com.jerry.meklg.common.tile.generator.TileEntityLargeWindGenerator",
        "com.CompactMekanismMachines.common.tile.TileEntityCompressedWindGenerator", "jp.example.mekanismgizmo.block.WindFusionBlockEntity",
        "com.pockyl.mekanismadvancedgenerators.blockentity.SolarGeneratorBlockEntity"}, remap = false)
abstract class RenewableProductionMixin {
    @WrapOperation(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"))
    private long mekenthalpy$limitProduction(BasicEnergyContainer buffer, long offered, Action action, AutomationType automation, Operation<Long> original) {
        var tile = (TileEntityMekanism) (Object) this;
        long limited = MachineUpgrades.hasInstalledParts(tile)
                ? MachineUpgrades.stats(tile).generatorProductionLimit(offered, buffer.getNeeded(), buffer.getMaxEnergy()) : offered;
        long accepted = limited - original.call(buffer, limited, action, automation);
        if (action.execute()) ((NativeGenerator.ProductionMeter) tile).mekenthalpy$recordProduction(accepted);
        return offered - accepted;
    }
}
