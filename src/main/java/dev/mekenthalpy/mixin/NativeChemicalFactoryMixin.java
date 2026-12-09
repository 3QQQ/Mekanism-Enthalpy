package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.tile.factory.TileEntityItemStackChemicalToItemStackFactory;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = TileEntityItemStackChemicalToItemStackFactory.class,
        targets = "com.jerry.mekextras.common.tile.factory.TileEntityExtraItemStackChemicalToItemStackFactory", remap = false)
abstract class NativeChemicalFactoryMixin {
    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;createModern(JLjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$createInfusingTank(long capacity, Predicate<ChemicalStack> validator,
                                                        IContentsListener listener, Operation<IChemicalTank> original) {
        var host = (TileEntityMekanism) (Object) this;
        return MekanismMachineSupport.supports(host)
                ? new AugmentableChemicalTank(host, capacity, ConstantPredicates.alwaysTrueBi(), ConstantPredicates.alwaysTrueBi(), validator, listener)
                : original.call(capacity, validator, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;inputModern(JLjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$createInputTank(long capacity, Predicate<ChemicalStack> validator,
                                                     IContentsListener listener, Operation<IChemicalTank> original) {
        var host = (TileEntityMekanism) (Object) this;
        return MekanismMachineSupport.supports(host)
                ? new AugmentableChemicalTank(host, capacity, ConstantPredicates.notExternal(), ConstantPredicates.alwaysTrueBi(), validator, listener)
                : original.call(capacity, validator, listener);
    }
}
