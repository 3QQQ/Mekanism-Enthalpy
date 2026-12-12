package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekThermalPart;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.core.util.helpers.FilterHelper", remap = false)
abstract class ThermalFilterTypeMixin {
    @Inject(method = "getFilterType", at = @At("RETURN"), cancellable = true)
    private static void mekenthalpy$filterType(ItemStack stack, CallbackInfoReturnable<String> result) {
        var part = MekThermalPart.forStack(stack);
        if ((part == MekThermalPart.ITEM_FILTER || part == MekThermalPart.FLUID_FILTER) && ThermalEndpoints.available()) {
            result.setReturnValue(part == MekThermalPart.ITEM_FILTER ? "item" : "fluid");
        }
    }
}
