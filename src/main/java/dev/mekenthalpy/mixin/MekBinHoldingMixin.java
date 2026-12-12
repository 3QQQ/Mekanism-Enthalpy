package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import net.minecraft.world.item.ItemStack;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BasicInventorySlot.class, remap = false)
abstract class MekBinHoldingMixin implements MekComponentHost.OwnedContainer, MekCarriedParts.Storage, MekComponentHost.NativeCapacity {
    @Shadow @Final private int limit;

    @Override
    public long mekenthalpy$baseCapacity() {
        return limit;
    }

    @Unique private double mekenthalpy$itemMultiplier;

    @Override
    public void mekenthalpy$setItemMultiplier(double multiplier) {
        mekenthalpy$itemMultiplier = multiplier;
    }

    @Unique private TileEntityMekanism mekenthalpy$componentHost;

    @Override
    public void mekenthalpy$setComponentHost(TileEntityMekanism tile) {
        mekenthalpy$componentHost = tile;
    }

    @Override
    public TileEntityMekanism mekenthalpy$componentHost() {
        return mekenthalpy$componentHost;
    }

    @Inject(method = "getLimit", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$expandCapacity(ItemStack stack, CallbackInfoReturnable<Integer> callback) {
        if (mekenthalpy$itemMultiplier > 1) {
            callback.setReturnValue((int) Math.min(Integer.MAX_VALUE, callback.getReturnValue() * mekenthalpy$itemMultiplier));
        } else if (mekenthalpy$componentHost != null) {
            callback.setReturnValue(MekComponentHost.intCapacity(mekenthalpy$componentHost, callback.getReturnValue()));
        }
    }
}

