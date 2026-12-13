package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** ECO's grid and migration simulator ask this wrapper, not its OmniCells delegate. */
@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.integration.ae2omnicells.ECOUniversalStorageCell", remap = false)
abstract class EcoUniversalHoldingMixin {
    @Shadow @Final private ItemStack stack;

    @ModifyReturnValue(method = "getTotalBytes()J", at = @At("RETURN"))
    private long mekenthalpy$capacity(long original) {
        return Holding.canEnchantAe2Cell(stack) ? Holding.capacity(stack, original) : original;
    }
}
