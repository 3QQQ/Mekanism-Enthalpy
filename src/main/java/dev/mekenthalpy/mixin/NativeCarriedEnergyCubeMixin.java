package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.attachments.containers.ComponentBackedContainer;
import mekanism.common.attachments.containers.energy.AttachedEnergy;
import mekanism.common.attachments.containers.energy.ComponentBackedEnergyContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ComponentBackedEnergyContainer.class, remap = false)
abstract class NativeCarriedEnergyCubeMixin extends ComponentBackedContainer<Long, AttachedEnergy> implements IEnergyContainer {
    protected NativeCarriedEnergyCubeMixin(ItemStack attachedTo, int containerIndex) {
        super(attachedTo, containerIndex);
    }

    @Shadow protected abstract long getNeeded(long stored);

    @Override
    public long getNeeded() {
        return getNeeded(getEnergy());
    }

    @ModifyReturnValue(method = "getMaxEnergy", at = @At("RETURN"))
    private long mekenthalpy$holdingCapacity(long capacity) {
        if (NativeStorageHolding.supportsEnergyCube(attachedTo.getItem())) {
            return Holding.capacity(attachedTo, MachineUpgrades.carriedStorageCapacity(attachedTo, capacity));
        }
        return attachedTo.is(Holding.NATIVE_EQUIPMENT) ? Holding.capacity(attachedTo, capacity) : capacity;
    }

    @ModifyReturnValue(method = {"getInsertRate", "getExtractRate"}, at = @At("RETURN"))
    private long mekenthalpy$carriedRate(long rate) {
        if (rate == Long.MAX_VALUE || !NativeStorageHolding.supportsEnergyCube(attachedTo.getItem())) return rate;
        return Holding.capacity(attachedTo, MachineUpgrades.carriedCubeRate(attachedTo, rate));
    }

    @ModifyReturnValue(method = "getNeeded(J)J", at = @At("RETURN"))
    private long mekenthalpy$blockOverCapacityInput(long needed) {
        return mekenthalpy$hasHoldingCapacity() ? Math.max(0, needed) : needed;
    }

    @ModifyReturnValue(method = "clampEnergy", at = @At("RETURN"))
    private long mekenthalpy$preserveExcessWhileDraining(long clamped, long requested) {
        return mekenthalpy$hasHoldingCapacity() && requested > clamped
                ? Math.max(clamped, Math.min(requested, getEnergy())) : clamped;
    }

    @Unique
    private boolean mekenthalpy$hasHoldingCapacity() {
        return NativeStorageHolding.supportsEnergyCube(attachedTo.getItem()) || attachedTo.is(Holding.NATIVE_EQUIPMENT);
    }
}
