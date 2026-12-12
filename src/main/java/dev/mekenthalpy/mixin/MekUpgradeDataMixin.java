package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.PartsUpgradeSnapshot;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.upgrade.MachineUpgradeData;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MachineUpgradeData.class, remap = false)
abstract class MekUpgradeDataMixin implements PartsUpgradeSnapshot {
    @Shadow @Final public IEnergyContainer energyContainer;
    @Unique private CompoundTag mekenthalpy$snapshot;

    @Inject(method = "<init>(ZLmekanism/common/tile/interfaces/IRedstoneControl$RedstoneControl;"
            + "Lmekanism/api/energy/IEnergyContainer;[ILmekanism/common/inventory/slot/EnergyInventorySlot;"
            + "Ljava/util/List;Ljava/util/List;ZLjava/util/List;)V", at = @At("RETURN"))
    private void mekenthalpy$captureBeforeReplacement(CallbackInfo callback) {
        if (energyContainer instanceof PartsUpgradeSnapshot snapshot) {
            mekenthalpy$snapshot = snapshot.mekenthalpy$partsSnapshot();
        }
    }

    @Override
    public CompoundTag mekenthalpy$partsSnapshot() {
        return mekenthalpy$snapshot;
    }
}
