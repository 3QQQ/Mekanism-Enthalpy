package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "jp.example.mekanismgizmo.block.HeatFusionBlockEntity", remap = false)
abstract class GizmoHeatGeneratorMixin implements NativeGenerator.Heat {
    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/BasicFluidTank;input(ILjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/BasicFluidTank;"))
    private BasicFluidTank mekenthalpy$expandLavaTank(int capacity, Predicate<FluidStack> validator, IContentsListener listener,
            Operation<BasicFluidTank> original) {
        return AugmentableFluidTank.input((TileEntityMekanism) (Object) this, capacity, validator, listener);
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/api/math/MathUtils;multiplyClamped(JJ)J"))
    private long mekenthalpy$improveHeatConversion(long nativeYield, @Local(name = "transfer") double transfer,
            @Local(name = "units") int units) {
        // Gizmo simulates heat per installed generator and scales its electricity credit by the same count.
        return MachineUpgrades.heatGeneratorYield((TileEntityMekanism) (Object) this, nativeYield, Math.abs(transfer) * units);
    }
}
