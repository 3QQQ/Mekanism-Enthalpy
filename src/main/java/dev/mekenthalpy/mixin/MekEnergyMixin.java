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
            // MEK tracks the effective maximum for adjustable machines. Applying that value twice inflates the GUI.
            if (tile.getLevel().isClientSide && (tile.supportsUpgrades()
                    || ((MachineEnergyContainer<?>) (Object) this).adjustableRates())) {
                return;
            }
            var parts = MachineParts.get(tile);
            if (parts != null && parts.storageMultiplier() > 1) {
                callback.setReturnValue(callback.getReturnValue().multiply(parts.storageMultiplier()));
            }
        }
    }

    @Inject(method = "getEnergyPerTick", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$efficiency(CallbackInfoReturnable<FloatingLong> callback) {
        // The native menu sends the adjusted value and writes it straight into the client container.
        if (tile != null && tile.getLevel() != null && !tile.getLevel().isClientSide && !tile.isRemoved()) {
            var parts = MachineParts.get(tile);
            var cost = callback.getReturnValue();
            double multiplier = parts == null ? 1 : parts.energyPerTickMultiplier();
            if (multiplier != 1 && !cost.isZero()) {
                var adjusted = cost.multiply(multiplier);
                callback.setReturnValue(adjusted.isZero() ? cost : adjusted);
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
        return parts == null || !parts.hasUpgradeData() ? null : parts.serializeNBT();
    }
}
