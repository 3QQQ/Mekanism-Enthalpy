package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.item.block.ItemBlockEnergyCube;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = ItemBlockEnergyCube.class, targets = "com.jerry.mekextras.common.item.block.ItemBlockExtraEnergyCube", remap = false)
abstract class NativeEnergyCubeItemMixin implements NativeStorageHolding.CubeItem {
    @ModifyExpressionValue(method = "appendHoverText", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/tier/EnergyCubeTier;getMaxEnergy()J"),
            @At(value = "INVOKE", target = "Lcom/jerry/mekextras/common/tier/ECTier;getMaxEnergy()J")})
    private long mekenthalpy$showHoldingCapacity(long capacity, ItemStack stack) {
        return NativeStorageHolding.supports(stack.getItem()) ? Holding.capacity(stack, MachineUpgrades.carriedStorageCapacity(stack, capacity)) : capacity;
    }
}
