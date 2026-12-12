package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntityBioGenerator", "mekanism.generators.common.tile.TileEntityHeatGenerator",
        "com.jerry.meklg.common.tile.generator.TileEntityLargeHeatGenerator"}, remap = false)
abstract class LiquidFuelGeneratorMixin implements NativeGenerator.LiquidFuel {
    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;input(Ljava/util/function/IntSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"))
    private VariableCapacityFluidTank mekenthalpy$expandFuelTank(IntSupplier capacity, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<VariableCapacityFluidTank> original) {
        return AugmentableFluidTank.input((TileEntityMekanism) (Object) this, capacity, validator, listener);
    }
}
