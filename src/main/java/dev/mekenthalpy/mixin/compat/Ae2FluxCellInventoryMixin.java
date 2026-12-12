package dev.mekenthalpy.mixin.compat;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "com.glodblock.github.appflux.common.me.cell.FluxCellInventory", remap = false)
abstract class Ae2FluxCellInventoryMixin {
    @ModifyArg(method = "insert", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(JJ)J"), index = 0)
    private long mekenthalpy$preserveOverCapacityEnergy(long remaining) {
        // After a capacity reduction the next insert must not subtract stored power.
        return Math.max(0, remaining);
    }
}
