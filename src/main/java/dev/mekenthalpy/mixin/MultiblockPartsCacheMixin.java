package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import dev.mekenthalpy.upgrade.MultiblockUpgrades;
import mekanism.common.lib.multiblock.MultiblockCache;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockCache.class, remap = false)
abstract class MultiblockPartsCacheMixin implements MultiblockUpgrades.Carrier {
    @Unique private final MultiblockUpgrades mekenthalpy$parts = new MultiblockUpgrades();

    @Inject(method = "apply", at = @At("HEAD"))
    private void mekenthalpy$restoreBeforeCapacityChecks(HolderLookup.Provider registries, MultiblockData data, CallbackInfo ci) {
        if (data instanceof MultiblockGeneratorSupport.Generator) {
            MultiblockGeneratorSupport.bindRuleHost(data);
            ((MultiblockUpgrades.Carrier) data).mekenthalpy$multiblockParts().copyFrom(mekenthalpy$parts);
        }
    }

    @Inject(method = "sync", at = @At("TAIL"))
    private void mekenthalpy$recordParts(MultiblockData data, CallbackInfo ci) {
        if (data instanceof MultiblockGeneratorSupport.Generator) {
            mekenthalpy$parts.copyFrom(((MultiblockUpgrades.Carrier) data).mekenthalpy$multiblockParts());
        }
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void mekenthalpy$loadParts(HolderLookup.Provider registries, CompoundTag tag, CallbackInfo ci) {
        mekenthalpy$parts.load(registries, tag);
    }

    @Inject(method = "save", at = @At("TAIL"))
    private void mekenthalpy$saveParts(HolderLookup.Provider registries, CompoundTag tag, CallbackInfo ci) {
        mekenthalpy$parts.save(registries, tag);
    }

    @Inject(method = "merge", at = @At("TAIL"))
    private void mekenthalpy$mergeParts(MultiblockCache<?> other, MultiblockCache.RejectContents rejected, CallbackInfo ci) {
        mekenthalpy$parts.merge(((MultiblockUpgrades.Carrier) other).mekenthalpy$multiblockParts(), rejected.rejectedItems);
    }

    @Override
    public MultiblockUpgrades mekenthalpy$multiblockParts() {
        return mekenthalpy$parts;
    }
}
