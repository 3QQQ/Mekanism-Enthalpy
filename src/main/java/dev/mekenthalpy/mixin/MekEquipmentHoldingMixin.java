package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import mekanism.common.capabilities.chemical.item.ItemStackMekanismChemicalHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemStackMekanismChemicalHandler.class, remap = false)
abstract class MekEquipmentHoldingMixin {
    @Inject(method = "load", at = @At("HEAD"))
    private void mekenthalpy$gearCapacity(CallbackInfo callback) {
        var handler = (ItemStackMekanismChemicalHandler<?, ?, ?>) (Object) this;
        var stack = handler.getStack();
        if (HoldingSupport.equipment(ForgeRegistries.ITEMS.getKey(stack.getItem()))) {
            MekCarriedParts.scale(handler.getChemicalTanks(null), HoldingSupport.factor(HoldingSupport.level(stack)));
        }
    }
}
