package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity", remap = false)
abstract class SophisticatedDataMixin implements HoldingSupport.Storage {
    @Unique private int mekenthalpy$level;

    @Override public int mekenthalpy$holding() { return mekenthalpy$level; }
    @Override public void mekenthalpy$holding(int level) { mekenthalpy$level = level; }

    @Inject(method = {"m_142466_", "load", "loadSynchronizedData"}, at = @At("HEAD"))
    private void mekenthalpy$read(CompoundTag tag, CallbackInfo callback) {
        if (tag.contains(HoldingSupport.KEY)) {
            mekenthalpy$level = HoldingSupport.read(tag);
        }
    }

    @Inject(method = "saveSynchronizedData", at = @At("TAIL"))
    private void mekenthalpy$save(CompoundTag tag, CallbackInfo callback) {
        if (mekenthalpy$level > 0) {
            tag.putInt(HoldingSupport.KEY, mekenthalpy$level);
        }
    }
}
