package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import mekanism.common.item.block.ItemBlockChemicalTank;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = ItemBlockChemicalTank.class, targets = "com.jerry.mekextras.common.item.block.ItemBlockExtraChemicalTank", remap = false)
abstract class NativeChemicalTankItemMixin implements NativeStorageHolding.StorageItem {
    @ModifyExpressionValue(method = "appendHoverText", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/tier/ChemicalTankTier;getStorage()J"),
            @At(value = "INVOKE", target = "Lcom/jerry/mekextras/common/tier/CTTier;getStorage()J")})
    private long mekenthalpy$showTankCapacity(long capacity, ItemStack stack) {
        return NativeStorageHolding.kind(stack.getItem()) == NativeStorageHolding.Kind.CHEMICAL ? NativeTankCapacity.carried(stack, capacity) : capacity;
    }
}
