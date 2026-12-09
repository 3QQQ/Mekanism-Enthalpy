package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.content.network.transmitter.LogisticalTransporterBase;
import mekanism.common.lib.inventory.TransitRequest;
import mekanism.common.tile.TileEntityBin;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(value = TileEntityBin.class, targets = "com.jerry.mekextras.common.tile.TileEntityExtraBin", remap = false)
abstract class NativeBinTileMixin {
    @Shadow(remap = false) private BlockCapabilityCache<IItemHandler, Direction> targetInventory;
    @Unique private NativeBinStorage mekenthalpy$storage;
    @Unique private NativeBinStorage.Slot mekenthalpy$slot;
    @Unique private int mekenthalpy$lastLimit;

    @Inject(method = "getInitialInventory", at = @At("RETURN"))
    private void mekenthalpy$bindSlot(IContentsListener listener, CallbackInfoReturnable<IInventorySlotHolder> callback) {
        var tile = (TileEntityMekanism) (Object) this;
        if (NativeStorageHolding.kind(tile) != NativeStorageHolding.Kind.BIN) return;
        var slots = callback.getReturnValue().getInventorySlots(null);
        if (slots.size() == 1 && slots.getFirst() instanceof NativeBinStorage.Slot slot) {
            mekenthalpy$slot = slot;
            mekenthalpy$storage = new NativeBinStorage(tile, slot.mekenthalpy$baseLimit());
            slot.mekenthalpy$bind(mekenthalpy$storage);
        }
    }

    @ModifyReturnValue(method = "onUpdateServer", at = @At("RETURN"))
    private boolean mekenthalpy$syncChangedLimit(boolean dirty) {
        if (mekenthalpy$storage == null) return dirty;
        int capacity = mekenthalpy$storage.capacity();
        if (capacity == mekenthalpy$lastLimit) return dirty;
        mekenthalpy$lastLimit = capacity;
        return true;
    }

    @Inject(method = "getReducedUpdateTag", at = @At("RETURN"))
    private void mekenthalpy$writeLimit(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> callback) {
        if (mekenthalpy$storage != null) callback.getReturnValue().putInt("mekenthalpy:bin_limit", mekenthalpy$storage.capacity());
    }

    @Inject(method = "handleUpdateTag", at = @At("HEAD"))
    private void mekenthalpy$readLimit(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo callback) {
        if (mekenthalpy$storage != null && tag.contains("mekenthalpy:bin_limit")) mekenthalpy$storage.sync(tag.getInt("mekenthalpy:bin_limit"));
    }

    @ModifyConstant(method = "onUpdateServer", constant = @Constant(intValue = 10))
    private int mekenthalpy$finishEjection(int original, @Local IItemHandler source, @Local TransitRequest.TransitResponse first) {
        if (mekenthalpy$slot == null) return original;
        var tile = (TileEntityMekanism) (Object) this;
        var rule = MachineUpgrades.bulkEjection(tile).orElse(null);
        if (rule == null) return original;
        boolean blocked = first.isEmpty();
        for (int i = 1; i < rule.requestsPerCycle() && !blocked && !mekenthalpy$slot.isEmpty(); i++) {
            var request = TransitRequest.anyItem(source, mekenthalpy$slot.getStack().getMaxStackSize());
            var response = request.eject(tile, targetInventory.getCapability(), 0, LogisticalTransporterBase::getColor);
            blocked = response.isEmpty();
            if (!blocked) response.useAll();
        }
        // Both bin implementations decrement delayTicks twice on waiting ticks.
        int ticks = mekenthalpy$slot.isEmpty() ? rule.idleTicks() : blocked ? rule.blockedTicks() : 1;
        return 2 * ticks - 1;
    }
}
