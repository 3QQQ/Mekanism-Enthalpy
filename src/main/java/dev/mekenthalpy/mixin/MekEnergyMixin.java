package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekEnergyBudget;
import dev.mekenthalpy.integration.thermal.PartsUpgradeSnapshot;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MachineEnergyContainer.class, remap = false)
abstract class MekEnergyMixin implements PartsUpgradeSnapshot, MekEnergyBudget.Owner {
    @Shadow @Final protected TileEntityMekanism tile;

    @Inject(method = "getMaxEnergy", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$applyThermalStorage(CallbackInfoReturnable<FloatingLong> callback) {
        if (tile != null && tile.getLevel() != null) {
            var parts = MachineParts.get(tile);
            if (parts != null && parts.storageMultiplier() > 1) {
                callback.setReturnValue(callback.getReturnValue().multiply(parts.storageMultiplier()));
            }
        }
    }

    @Inject(method = "getEnergyPerTick", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$efficiency(CallbackInfoReturnable<FloatingLong> callback) {
        if (tile != null && tile.getLevel() != null) {
            var parts = MachineParts.get(tile);
            var cost = callback.getReturnValue();
            if (parts != null && parts.energyUsage() < 1 && !cost.isZero()) {
                var discounted = cost.multiply(parts.energyUsage());
                callback.setReturnValue(discounted.isZero() ? cost : discounted);
            }
        }
    }

    @Override
    public MachineParts mekenthalpy$machineParts() {
        return MachineParts.get(tile);
    }

    @Override
    public CompoundTag mekenthalpy$partsSnapshot() {
        var parts = MachineParts.get(tile);
        return parts == null || !parts.hasParts() ? null : parts.serializeNBT();
    }
}
