package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.mekanism.NativeTankCapacity;
import mekanism.common.item.block.machine.ItemBlockFluidTank;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = ItemBlockFluidTank.class, targets = "com.jerry.mekextras.common.item.block.machine.ItemBlockExtraFluidTank", remap = false)
abstract class NativeFluidTankItemMixin implements NativeStorageHolding.StorageItem {
    @ModifyExpressionValue(method = "addStats", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/tier/FluidTankTier;getStorage()I"),
            @At(value = "INVOKE", target = "Lcom/jerry/mekextras/common/tier/FTTier;getStorage()I")})
    private int mekenthalpy$showHoldingCapacity(int capacity, ItemStack stack) {
        return NativeStorageHolding.kind(stack.getItem()) == NativeStorageHolding.Kind.FLUID ? NativeTankCapacity.carried(stack, capacity) : capacity;
    }
}
