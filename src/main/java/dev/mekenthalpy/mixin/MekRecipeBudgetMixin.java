package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekEnergyBudget;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.math.FloatingLong;
import mekanism.api.math.FloatingLongSupplier;
import mekanism.api.recipes.cache.CachedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = CachedRecipe.class, remap = false)
abstract class MekRecipeBudgetMixin {
    @Unique private MekEnergyBudget.Owner mekenthalpy$owner;

    @Inject(method = "setEnergyRequirements", at = @At("RETURN"))
    private void mekenthalpy$rememberOwner(FloatingLongSupplier perTick, IEnergyContainer energy,
                                          CallbackInfoReturnable<CachedRecipe<?>> callback) {
        mekenthalpy$owner = energy instanceof MekEnergyBudget.Owner host ? host : null;
    }

    // In 10.4.16 the native division can reject exactly one fractional payment (e.g. 43.7454 / 43.7454).
    @Redirect(method = "calculateOperationsThisTick", at = @At(value = "INVOKE",
            target = "Lmekanism/api/math/FloatingLong;divideToInt(Lmekanism/api/math/FloatingLong;)I"))
    private int mekenthalpy$affordable(FloatingLong stored, FloatingLong cost) {
        if (mekenthalpy$owner != null && cost.getDecimal() != 0) {
            var parts = mekenthalpy$owner.mekenthalpy$machineParts();
            if (parts != null && parts.energyUsage() < 1) {
                return MekEnergyBudget.available(stored, cost);
            }
        }
        return stored.divideToInt(cost);
    }
}
