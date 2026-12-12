package dev.mekenthalpy.mixin;

import cofh.thermal.dynamics.grid.fluid.FluidGrid;
import cofh.thermal.dynamics.grid.fluid.GridFluidStorage;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "cofh.thermal.dynamics.grid.fluid.FluidGrid", remap = false)
abstract class DynamicsFluidMergeMixin {
    @Redirect(method = "onMerge(Lcofh/thermal/dynamics/grid/fluid/FluidGrid;)V",
            at = @At(value = "INVOKE", target = "Lcofh/thermal/dynamics/grid/fluid/GridFluidStorage;getFluid()Lnet/minecraftforge/fluids/FluidStack;"),
            require = 0, allow = 1)
    private FluidStack mekenthalpy$useDonorTypeForEmptyGrid(GridFluidStorage storage, FluidGrid donor) {
        // Dynamics sums the amounts separately. Only choose the stack used for the resulting fluid type and tag.
        FluidStack current = storage.getFluid();
        return current.isEmpty() ? donor.getFluid() : current;
    }
}
