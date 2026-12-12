package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.MultiblockCapacities;
import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.energy.VariableCapacityEnergyContainer;
import mekanism.common.lib.multiblock.MultiblockData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.content.turbine.TurbineMultiblockData",
        "mekanism.generators.common.content.fusion.FusionReactorMultiblockData",
        "com.jerry.genextras.common.content.naquadah.NaquadahReactorMultiblockData",
        "igentuman.bfr.common.content.fusion.BFReactorMultiblockData"}, remap = false)
abstract class MultiblockGeneratorEnergyMixin implements MultiblockGeneratorSupport.Power {
    @Group(name = "sharedEnergy", min = 1)
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/VariableCapacityEnergyContainer;create(Ljava/util/function/LongSupplier;Ljava/util/function/Predicate;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/VariableCapacityEnergyContainer;"), require = 0)
    private VariableCapacityEnergyContainer mekenthalpy$expandTurbineBuffer(LongSupplier base, Predicate<AutomationType> canExtract,
            Predicate<AutomationType> canInsert, IContentsListener listener, Operation<VariableCapacityEnergyContainer> original) {
        return new MultiblockCapacities.Energy((MultiblockData) (Object) this, base, canExtract, canInsert, listener);
    }

    @Group(name = "sharedEnergy", min = 1)
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/VariableCapacityEnergyContainer;output(Ljava/util/function/LongSupplier;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/VariableCapacityEnergyContainer;"), require = 0)
    private VariableCapacityEnergyContainer mekenthalpy$expandReactorBuffer(LongSupplier base, IContentsListener listener,
            Operation<VariableCapacityEnergyContainer> original) {
        return new MultiblockCapacities.Energy((MultiblockData) (Object) this, base, ConstantPredicates.alwaysTrue(),
                automation -> automation == AutomationType.INTERNAL, listener);
    }
}
