package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.MultiblockCapacities;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.lib.multiblock.MultiblockData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.content.fission.FissionReactorMultiblockData",
        "mekanism.generators.common.content.fusion.FusionReactorMultiblockData",
        "com.jerry.genextras.common.content.naquadah.NaquadahReactorMultiblockData",
        "igentuman.bfr.common.content.fusion.BFReactorMultiblockData"}, remap = false)
abstract class MultiblockReactorSteamMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lmekanism/common/capabilities/chemical/VariableCapacityChemicalTank;output(Lmekanism/common/lib/multiblock/MultiblockData;Ljava/util/function/LongSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$expandHeatedCoolant(MultiblockData data, LongSupplier base, Predicate<ChemicalStack> validator,
            IContentsListener listener, Operation<IChemicalTank> original) {
        return new MultiblockCapacities.Chemical(data, base, validator, listener, false);
    }
}
