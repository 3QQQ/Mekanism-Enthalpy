package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import mekanism.api.Action;
import mekanism.api.fluid.ISidedFluidHandler;
import mekanism.common.capabilities.proxy.ProxyFluidHandler;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ProxyFluidHandler.class, remap = false)
abstract class MekFluidFilterMixin {
    @Shadow @Final private ISidedFluidHandler fluidHandler;

    @Inject(method = "insertFluid(ILnet/minecraftforge/fluids/FluidStack;Lmekanism/api/Action;)Lnet/minecraftforge/fluids/FluidStack;",
            at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$filterTank(int tank, FluidStack stack, Action action, CallbackInfoReturnable<FluidStack> callback) {
        if (mekenthalpy$rejects(stack)) {
            callback.setReturnValue(stack);
        }
    }

    @Inject(method = "insertFluid(Lnet/minecraftforge/fluids/FluidStack;Lmekanism/api/Action;)Lnet/minecraftforge/fluids/FluidStack;",
            at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$filterAll(FluidStack stack, Action action, CallbackInfoReturnable<FluidStack> callback) {
        if (mekenthalpy$rejects(stack)) {
            callback.setReturnValue(stack);
        }
    }

    @Inject(method = "isFluidValid", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$validate(int tank, FluidStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (mekenthalpy$rejects(stack)) {
            callback.setReturnValue(false);
        }
    }

    @Unique
    private boolean mekenthalpy$rejects(FluidStack stack) {
        if (!stack.isEmpty() && fluidHandler instanceof BlockEntity block) {
            var parts = MachineParts.get(block);
            return parts != null && !parts.acceptsFluid(stack);
        }
        return false;
    }
}
