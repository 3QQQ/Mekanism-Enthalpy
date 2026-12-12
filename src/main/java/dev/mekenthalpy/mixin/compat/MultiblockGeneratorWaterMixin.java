package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.MultiblockCapacities;
import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.lib.multiblock.MultiblockData;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.content.turbine.TurbineMultiblockData",
        "mekanism.generators.common.content.fission.FissionReactorMultiblockData",
        "mekanism.generators.common.content.fusion.FusionReactorMultiblockData",
        "com.jerry.genextras.common.content.naquadah.NaquadahReactorMultiblockData",
        "igentuman.bfr.common.content.fusion.BFReactorMultiblockData"}, remap = false)
abstract class MultiblockGeneratorWaterMixin implements MultiblockGeneratorSupport.Generator {
    @Group(name = "sharedWater", min = 1)
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;input(Lmekanism/common/lib/multiblock/MultiblockData;Ljava/util/function/IntSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"), require = 0)
    private VariableCapacityFluidTank mekenthalpy$expandCoolingWater(MultiblockData data, IntSupplier base, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<VariableCapacityFluidTank> original) {
        return new MultiblockCapacities.Fluid(data, base, validator, listener, true);
    }

    @Group(name = "sharedWater", min = 1)
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;output(Lmekanism/common/lib/multiblock/MultiblockData;Ljava/util/function/IntSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"), require = 0)
    private VariableCapacityFluidTank mekenthalpy$expandCondensate(MultiblockData data, IntSupplier base, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<VariableCapacityFluidTank> original) {
        return new MultiblockCapacities.Fluid(data, base, validator, listener, false);
    }
}
