package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.CompactMekanismMachines.common.tile.TileEntityCompactFissionReactor",
        "com.nanaios.CompactMekanismMachinesPlus.common.tile.TileEntityCompactFusionReactor",
        "com.rafaellopes.compactfusiontweaks.common.tile.TileEntityCompactNaquadah"}, remap = false)
abstract class CompactReactorSteamCapacityMixin {
    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/chemical/VariableCapacityChemicalTank;output(Ljava/util/function/LongSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$expandHeatedCoolant(LongSupplier capacity, Predicate<ChemicalStack> validator,
            IContentsListener listener, Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, ConstantPredicates.alwaysTrueBi(),
                ConstantPredicates.internalOnly(), validator, null, listener);
    }
}
