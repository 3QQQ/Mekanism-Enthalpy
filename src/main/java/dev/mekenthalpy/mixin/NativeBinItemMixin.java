package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import mekanism.common.item.block.ItemBlockBin;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = ItemBlockBin.class, targets = "com.jerry.mekextras.common.item.block.ItemBlockExtraBin", remap = false)
abstract class NativeBinItemMixin implements NativeStorageHolding.StorageItem {
    @ModifyExpressionValue(method = "addStats", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/tier/BinTier;getStorage()I"),
            @At(value = "INVOKE", target = "Lcom/jerry/mekextras/common/tier/BTier;getStorage()I")})
    private int mekenthalpy$showBinCapacity(int base, ItemStack stack) {
        return NativeStorageHolding.kind(stack.getItem()) == NativeStorageHolding.Kind.BIN ? NativeBinStorage.carried(stack, base) : base;
    }
}
