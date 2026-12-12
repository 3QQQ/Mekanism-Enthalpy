package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.common.inventory.ItemStackMekanismInventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemStackMekanismInventory.class, remap = false)
abstract class MekCarriedBinMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$loadCarriedCapacity(ItemStack stack, CallbackInfo callback) {
        double multiplier = MekCarriedParts.multiplier(stack, MekComponentHost.BIN);
        if (multiplier > 1) {
            var inventory = (ItemStackMekanismInventory) (Object) this;
            MekCarriedParts.scale(inventory.getInventorySlots(null), multiplier);
        }
    }
}
