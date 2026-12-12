package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"appeng.items.storage.BasicStorageCell", "io.github.projectet.ae2things.item.DISKDrive"}, remap = false)
abstract class AeCellHoldingMixin implements HoldingSupport.StorageCell {
    @Inject(method = "getBytes(Lnet/minecraft/world/item/ItemStack;)I", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$capacity(ItemStack stack, CallbackInfoReturnable<Integer> result) {
        result.setReturnValue(HoldingSupport.scale(result.getReturnValueI(), HoldingSupport.level(stack)));
    }
}
