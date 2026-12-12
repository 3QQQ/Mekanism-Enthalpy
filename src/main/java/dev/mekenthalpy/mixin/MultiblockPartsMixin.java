package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MultiblockCapacities;
import dev.mekenthalpy.upgrade.MultiblockUpgrades;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MultiblockData.class, remap = false)
abstract class MultiblockPartsMixin implements MultiblockUpgrades.LiveCarrier, MultiblockCapacities.Holder {
    @Unique private final MultiblockUpgrades mekenthalpy$parts = new MultiblockUpgrades();
    @Unique private final MultiblockCapacities mekenthalpy$capacities = new MultiblockCapacities();
    @Unique private BlockEntity mekenthalpy$host;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void mekenthalpy$rememberFormationHost(BlockEntity tile, CallbackInfo ci) {
        mekenthalpy$host = tile;
    }

    @Override
    public MultiblockUpgrades mekenthalpy$multiblockParts() {
        return mekenthalpy$parts;
    }

    @Override
    public BlockEntity mekenthalpy$formationHost() {
        return mekenthalpy$host;
    }

    @Override
    public void mekenthalpy$setFormationHost(BlockEntity host) {
        mekenthalpy$host = host;
    }

    @Override
    public MultiblockCapacities mekenthalpy$capacities() {
        return mekenthalpy$capacities;
    }
}
