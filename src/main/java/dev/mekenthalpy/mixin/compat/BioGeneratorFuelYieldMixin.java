package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntityBioGenerator", remap = false)
abstract class BioGeneratorFuelYieldMixin implements NativeGenerator.BioFuel {
    @Unique private long mekenthalpy$production;

    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void mekenthalpy$beginFuelTick(CallbackInfoReturnable<Boolean> callback) {
        mekenthalpy$production = 0;
    }

    @WrapOperation(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"), require = 2)
    private long mekenthalpy$creditFuel(BasicEnergyContainer buffer, long nativeYield, Action action, AutomationType automation,
            Operation<Long> original, @Share("fuelYield") LocalLongRef fuelYield) {
        if (action.simulate()) {
            var tile = (TileEntityMekanism) (Object) this;
            fuelYield.set(MachineUpgrades.hasInstalledParts(tile) ? MachineUpgrades.stats(tile).bioFuelYield(nativeYield) : nativeYield);
            return original.call(buffer, fuelYield.get(), action, automation);
        }
        // The native fuel debit occurs between the simulation and commit for this same millibucket.
        long plannedYield = fuelYield.get();
        long remainder = original.call(buffer, plannedYield, action, automation);
        mekenthalpy$production = plannedYield - remainder;
        return remainder;
    }

    @Override
    public void mekenthalpy$trackBioProduction(MekanismContainer menu) {
        menu.track(SyncableLong.create(this::mekenthalpy$lastBioProduction, value -> mekenthalpy$production = value));
    }

    @ModifyReturnValue(method = "getProductionRate", at = @At("RETURN"))
    private long mekenthalpy$actualBioProduction(long nominal) {
        return mekenthalpy$production;
    }

    @Override
    public long mekenthalpy$lastBioProduction() {
        return mekenthalpy$production;
    }
}
