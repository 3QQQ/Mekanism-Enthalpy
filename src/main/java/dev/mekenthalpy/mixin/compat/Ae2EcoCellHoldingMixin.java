package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell", remap = false)
abstract class Ae2EcoCellHoldingMixin {
    @Shadow @Final protected ItemStack cellStack;

    @ModifyReturnValue(method = "getTotalBytes()J", at = @At("RETURN"))
    private long mekenthalpy$expandStorageBytes(long bytes) {
        return Holding.canEnchantAe2Cell(cellStack) ? Holding.capacity(cellStack, bytes) : bytes;
    }
}
