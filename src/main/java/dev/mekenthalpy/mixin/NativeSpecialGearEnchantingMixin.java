package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.item.Holding;
import mekanism.common.item.gear.ItemAtomicDisassembler;
import mekanism.common.item.gear.ItemFlamethrower;
import mekanism.common.item.gear.ItemMekaTool;
import mekanism.common.item.gear.ItemSpecialArmor;
import net.minecraft.core.Holder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {ItemAtomicDisassembler.class, ItemFlamethrower.class, ItemMekaTool.class, ItemSpecialArmor.class}, remap = false)
abstract class NativeSpecialGearEnchantingMixin {
    @ModifyReturnValue(method = "isEnchantable", at = @At("RETURN"))
    private boolean mekenthalpy$allowHolding(boolean allowed, ItemStack stack) {
        return allowed || Holding.canEnchantNativeEquipment(stack);
    }

    @ModifyReturnValue(method = {"supportsEnchantment", "isPrimaryItemFor"}, at = @At("RETURN"))
    private boolean mekenthalpy$onlyHoldingOnRestrictedGear(boolean allowed, ItemStack stack, Holder<Enchantment> enchantment) {
        return allowed && (!Holding.canEnchantNativeEquipment(stack) || enchantment.is(Holding.ID));
    }

    @Unique
    public int getEnchantmentValue(ItemStack stack) {
        int original = ((Item) (Object) this).getEnchantmentValue();
        return original == 0 && Holding.canEnchantNativeEquipment(stack) ? 10 : original;
    }
}
