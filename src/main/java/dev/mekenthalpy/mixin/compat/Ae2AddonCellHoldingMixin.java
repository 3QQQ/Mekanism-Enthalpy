package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {
        "io.github.projectet.ae2things.item.DISKDrive",
        "io.github.lapis256.ae2_mega_things.item.AbstractDISKDrive",
        "com.the9grounds.aeadditions.item.storage.StorageCell",
        "com.the9grounds.aeadditions.item.storage.SuperStorageCell",
        "com.the9grounds.aeadditions.item.storage.DiskCell"
}, remap = false)
abstract class Ae2AddonCellHoldingMixin {
    @ModifyReturnValue(method = "getBytes(Lnet/minecraft/world/item/ItemStack;)I", at = @At("RETURN"))
    private int mekenthalpy$expandStorageBytes(int bytes, ItemStack cell) {
        return Holding.canEnchantAe2Cell(cell) ? Holding.capacity(cell, bytes) : bytes;
    }
}
