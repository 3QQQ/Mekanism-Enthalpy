package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import mekanism.common.item.gear.ItemAtomicDisassembler;
import mekanism.common.item.gear.ItemFlamethrower;
import mekanism.common.item.gear.ItemMekaTool;
import mekanism.common.item.gear.ItemSpecialArmor;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {ItemSpecialArmor.class, ItemMekaTool.class, ItemAtomicDisassembler.class, ItemFlamethrower.class}, remap = false)
abstract class MekHoldingBookMixin {
    @Inject(method = "isBookEnchantable", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$onlyHolding(ItemStack stack, ItemStack book, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ() && book.getItem() instanceof EnchantedBookItem && HoldingSupport.canEnchantEquipment(stack)) {
            var list = EnchantedBookItem.getEnchantments(book);
            if (list.size() == 1 && HoldingSupport.ID.toString().equals(list.getCompound(0).getString("id"))) {
                callback.setReturnValue(true);
            }
        }
    }

    @Inject(method = "canApplyAtEnchantingTable", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$allowHolding(ItemStack stack, Enchantment enchantment, CallbackInfoReturnable<Boolean> callback) {
        if (!callback.getReturnValueZ() && HoldingSupport.ID.equals(ForgeRegistries.ENCHANTMENTS.getKey(enchantment))
                && HoldingSupport.canEnchantEquipment(stack)) {
            callback.setReturnValue(true);
        }
    }
}
