package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.TankSplitPlan", remap = false)
abstract class SophisticatedTankSplitPlanMixin {
    @ModifyArg(method = "create", at = @At(value = "INVOKE",
            target = "Lnet/p3pp3rf1y/sophisticatedstorage/block/TankTier;capacity(ID)I"), index = 1)
    private static double mekenthalpy$useExpandedPartCapacity(double nativeMultiplier) {
        return nativeMultiplier * SophisticatedHolding.tankSplitMultiplier();
    }
}
