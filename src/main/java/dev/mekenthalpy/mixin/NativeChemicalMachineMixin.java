package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.prefab.TileEntityAdvancedElectricMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {TileEntityAdvancedElectricMachine.class, TileEntityMetallurgicInfuser.class}, remap = false)
abstract class NativeChemicalMachineMixin {
    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;createModern(JLjava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$createProcessingTank(long capacity,
             BiPredicate<ChemicalStack, AutomationType> canExtract, BiPredicate<ChemicalStack, AutomationType> canInsert,
             Predicate<ChemicalStack> validator, IContentsListener listener, Operation<IChemicalTank> original) {
        var host = (TileEntityMekanism) (Object) this;
        return MekanismMachineSupport.isNativeChemicalMachine(host)
                ? new AugmentableChemicalTank(host, capacity, canExtract, canInsert, validator, listener)
                : original.call(capacity, canExtract, canInsert, validator, listener);
    }

    @WrapOperation(method = "getInitialEnergyContainers", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/MachineEnergyContainer;input(Lmekanism/common/tile/base/TileEntityMekanism;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/MachineEnergyContainer;"))
    private MachineEnergyContainer<?> mekenthalpy$createProcessingEnergy(TileEntityMekanism host, IContentsListener listener,
                                                                         Operation<MachineEnergyContainer<?>> original) {
        return MekanismMachineSupport.isNativeChemicalMachine(host) || MekanismMachineSupport.isAddonProcessingMachine(host)
                ? new AugmentableMachineEnergy<>(host, listener) : original.call(host, listener);
    }
}
