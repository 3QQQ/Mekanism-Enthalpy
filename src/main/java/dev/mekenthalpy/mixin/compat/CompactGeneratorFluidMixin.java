package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;

@Pseudo
@Mixin(targets = {"com.CompactMekanismMachines.common.tile.TileEntityCompactIndustrialTurbine",
        "com.nanaios.CompactMekanismMachinesPlus.common.tile.TileEntityCompactFusionReactor",
        "com.rafaellopes.compactfusiontweaks.common.tile.TileEntityCompactNaquadah"}, remap = false)
abstract class CompactGeneratorFluidMixin implements MachineUpgrades.FluidCapacityHost {
    @Group(name = "workingFluidBuffer", min = 1)
    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;input(Ljava/util/function/IntSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"), require = 0)
    private VariableCapacityFluidTank mekenthalpy$expandWaterInput(IntSupplier capacity, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<VariableCapacityFluidTank> original) {
        return AugmentableFluidTank.input((TileEntityMekanism) (Object) this, capacity, validator, listener);
    }

    @Group(name = "workingFluidBuffer", min = 1)
    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;output(Ljava/util/function/IntSupplier;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"), require = 0)
    private VariableCapacityFluidTank mekenthalpy$expandCondensateOutput(IntSupplier capacity, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<VariableCapacityFluidTank> original) {
        return AugmentableFluidTank.output((TileEntityMekanism) (Object) this, capacity, validator, listener);
    }

    @Override
    public boolean supportsProcessingFluidCapacity() {
        return ((TileEntityMekanism) (Object) this).getFluidTanks(null).stream().anyMatch(
                tank -> tank instanceof AugmentableFluidTank augmented && augmented.nativeCapacity() < Integer.MAX_VALUE);
    }
}
