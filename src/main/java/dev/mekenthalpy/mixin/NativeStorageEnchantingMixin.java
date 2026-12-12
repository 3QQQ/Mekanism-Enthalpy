package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Item.class)
abstract class NativeStorageEnchantingMixin {
    @ModifyReturnValue(method = "isEnchantable", at = @At("RETURN"))
    private boolean mekenthalpy$allowStorageEnchanting(boolean allowed, ItemStack stack) {
        return allowed || Holding.canEnchantNativeEquipment(stack) || Holding.canEnchantAe2Cell(stack) || SophisticatedHolding.canEnchant(stack)
                || stack.getCount() == 1 && NativeStorageHolding.supports(stack.getItem()) && stack.is(Holding.CONTAINERS);
    }

    @ModifyReturnValue(method = "getEnchantmentValue", at = @At("RETURN"))
    private int mekenthalpy$storageEnchantability(int value) {
        var item = (Item) (Object) this;
        return value == 0 && (NativeStorageHolding.supports(item) || item.builtInRegistryHolder().is(Holding.NATIVE_EQUIPMENT)
                || item.builtInRegistryHolder().is(Holding.AE2_CELLS) || SophisticatedHolding.supports(item)) ? 10 : value;
    }
}
