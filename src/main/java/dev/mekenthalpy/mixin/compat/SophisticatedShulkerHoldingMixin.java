package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.ShulkerBoxBlock", remap = false)
abstract class SophisticatedShulkerHoldingMixin {
    @Inject(method = "addShulkerContentsToStack", at = @At("RETURN"))
    private void mekenthalpy$keepHoldingWhenPickedUp(ItemStack stack, StorageBlockEntity storage, CallbackInfo ci) {
        SophisticatedHolding.copyToItem(storage, stack);
    }
}
