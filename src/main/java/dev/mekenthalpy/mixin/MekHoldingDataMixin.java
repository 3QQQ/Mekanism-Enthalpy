package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class MekHoldingDataMixin implements HoldingSupport.Storage {
    @Unique private int mekenthalpy$level;

    @Override public int mekenthalpy$holding() { return mekenthalpy$level; }

    @Override public void mekenthalpy$holding(int level) { mekenthalpy$level = level; }

    @Inject(method = {"load", "m_142466_"}, at = @At("HEAD"))
    private void mekenthalpy$load(CompoundTag tag, CallbackInfo callback) {
        // Increase the limit before Mekanism restores inventory, fluid, chemical and energy containers.
        if (tag.contains(HoldingSupport.KEY)) {
            HoldingSupport.place((TileEntityMekanism) (Object) this, HoldingSupport.read(tag));
        }
    }

    @Inject(method = {"saveAdditional", "m_183515_"}, at = @At("TAIL"))
    private void mekenthalpy$save(CompoundTag tag, CallbackInfo callback) {
        if (mekenthalpy$level > 0) {
            tag.putInt(HoldingSupport.KEY, mekenthalpy$level);
        }
    }

    @Inject(method = "getReducedUpdateTag", at = @At("RETURN"))
    private void mekenthalpy$update(CallbackInfoReturnable<CompoundTag> callback) {
        if (mekenthalpy$level > 0) {
            callback.getReturnValue().putInt(HoldingSupport.KEY, mekenthalpy$level);
        }
    }

    @Inject(method = "handleUpdateTag", at = @At("HEAD"))
    private void mekenthalpy$receive(CompoundTag tag, CallbackInfo callback) {
        if (tag.contains(HoldingSupport.KEY)) {
            mekenthalpy$level = HoldingSupport.read(tag);
        }
    }
}
