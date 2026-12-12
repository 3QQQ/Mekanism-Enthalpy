package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.PartsUpgradeSnapshot;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.upgrade.IUpgradeData;
import mekanism.common.upgrade.MachineUpgradeData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityFactory.class, remap = false)
abstract class MekFactoryMixin {
    @Inject(method = "parseUpgradeData", at = @At("TAIL"))
    private void mekenthalpy$restoreParts(IUpgradeData upgradeData, CallbackInfo callback) {
        if (upgradeData instanceof MachineUpgradeData nativeData && upgradeData instanceof PartsUpgradeSnapshot snapshot
                && snapshot.mekenthalpy$partsSnapshot() != null) {
            var factory = (TileEntityFactory<?>) (Object) this;
            var parts = MachineParts.get(factory);
            if (parts != null) {
                parts.readUpgradeSnapshot(snapshot.mekenthalpy$partsSnapshot());
                // The native upgrade reload can clamp storage before the Thermal parts are restored.
                factory.getEnergyContainer().setEnergy(nativeData.energyContainer.getEnergy());
            }
        }
    }
}
