package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekStructureParts;
import dev.mekenthalpy.integration.thermal.MekStructureParts.CacheSnapshot;
import mekanism.common.lib.multiblock.MultiblockCache;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockCache.class, remap = false)
abstract class MekStructureCacheMixin implements CacheSnapshot {
    @Unique private CompoundTag mekenthalpy$structureSnapshot = new CompoundTag();

    @Inject(method = "apply", at = @At("HEAD"))
    private void mekenthalpy$restoreParts(MultiblockData data, CallbackInfo callback) {
        if (MekStructureParts.kind(data) != null) {
            MekStructureParts.of(data).restore(mekenthalpy$structureSnapshot);
        }
    }

    @Inject(method = "sync", at = @At("TAIL"))
    private void mekenthalpy$captureParts(MultiblockData data, CallbackInfo callback) {
        if (MekStructureParts.kind(data) != null) {
            mekenthalpy$structureSnapshot = MekStructureParts.of(data).snapshot();
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void mekenthalpy$readParts(CompoundTag tag, CallbackInfo callback) {
        mekenthalpy$structureSnapshot = tag.getCompound(MekStructureParts.NBT_KEY).copy();
    }

    @Inject(method = "save", at = @At("TAIL"))
    private void mekenthalpy$writeParts(CompoundTag tag, CallbackInfo callback) {
        if (!mekenthalpy$structureSnapshot.isEmpty()) {
            tag.put(MekStructureParts.NBT_KEY, mekenthalpy$structureSnapshot.copy());
        }
    }

    @Inject(method = "merge", at = @At("TAIL"))
    private void mekenthalpy$mergeParts(MultiblockCache<?> source, MultiblockCache.RejectContents rejected, CallbackInfo callback) {
        var inherited = ((CacheSnapshot) source).mekenthalpy$sharedSnapshot();
        if (mekenthalpy$structureSnapshot.isEmpty()) {
            mekenthalpy$structureSnapshot = inherited.copy();
        } else {
            for (String slot : MachineParts.SOCKET_KEYS) {
                var part = ItemStack.of(inherited.getCompound(slot));
                if (!part.isEmpty()) {
                    rejected.rejectedItems.add(part);
                }
            }
        }
    }

    @Override
    public CompoundTag mekenthalpy$sharedSnapshot() {
        return mekenthalpy$structureSnapshot;
    }
}

