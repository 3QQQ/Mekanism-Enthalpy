package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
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
@Mixin(targets = "fr.iglee42.evolvedmekanism.tiles.machine.TileEntityFluidAlloyer", remap = false)
abstract class EvolvedFluidAlloyerMixin implements MachineUpgrades.FluidCapacityHost {
    @Override
    public boolean supportsProcessingFluidCapacity() {
        return true;
    }

    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/BasicFluidTank;input(ILjava/util/function/Predicate;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/BasicFluidTank;"), require = 3)
    private BasicFluidTank mekenthalpy$createInput(int capacity, Predicate<FluidStack> canInsert, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<BasicFluidTank> original) {
        return AugmentableFluidTank.input((TileEntityMekanism) (Object) this, capacity, canInsert, validator, listener);
    }

    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/BasicFluidTank;output(ILmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/BasicFluidTank;"))
    private BasicFluidTank mekenthalpy$createOutput(int capacity, IContentsListener listener, Operation<BasicFluidTank> original) {
        return AugmentableFluidTank.output((TileEntityMekanism) (Object) this, capacity, listener);
    }
}
