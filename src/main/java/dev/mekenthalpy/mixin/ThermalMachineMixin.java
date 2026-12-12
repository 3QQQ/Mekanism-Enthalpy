package dev.mekenthalpy.mixin;

import cofh.lib.common.inventory.ItemStorageCoFH;
import cofh.thermal.lib.common.block.entity.AugmentableBlockEntity;
import dev.mekenthalpy.integration.thermal.CofhParts;
import dev.mekenthalpy.integration.thermal.MachineParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.common.block.entity.MachineBlockEntity", remap = false)
abstract class ThermalMachineMixin implements CofhParts.MachineCharger {
    @Shadow protected ItemStorageCoFH chargeSlot;
    @Shadow protected int process;
    @Shadow protected int processTick;

    @Override
    public ItemStorageCoFH mekenthalpy$chargeSlot() {
        return chargeSlot;
    }

    @Inject(method = "tickServer", at = @At("TAIL"))
    private void mekenthalpy$updateUpgradeInput(CallbackInfo callback) {
        var parts = MachineParts.get((AugmentableBlockEntity) (Object) this);
        if (parts != null) {
            parts.tickThermalUpgrades();
        }
    }

    @Inject(method = "processTick", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$payForFasterWork(CallbackInfoReturnable<Integer> callback) {
        var target = (AugmentableBlockEntity) (Object) this;
        var parts = MachineParts.get(target);
        if (parts == null || process <= 0 || processTick <= 0) {
            return;
        }
        double speed = parts.speedMultiplier();
        if (speed <= 1) {
            return;
        }

        var energy = target.getEnergyStorage();
        // Keep the recipe's total FE cost. No unpaid work or negative carry is introduced.
        int paid = (int) Math.min(Math.min(process, energy.getEnergyStored()), Math.ceil(processTick * speed));
        energy.modify(-paid);
        process -= paid;
        if (paid > 0) {
            target.setChanged();
        }
        callback.setReturnValue(paid);
    }
}
