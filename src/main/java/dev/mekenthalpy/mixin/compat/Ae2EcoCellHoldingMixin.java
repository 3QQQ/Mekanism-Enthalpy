package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cn.dancingsnow.neoecoae.grid.storage.cell.ECOStorageCell", remap = false)
abstract class Ae2EcoCellHoldingMixin {
    @Shadow @Final protected ItemStack cellStack;
    @Shadow public abstract long getUsedBytes();
    @Shadow public abstract long getTotalBytes();

    // A partial last byte may still report unused units after a grindstone reduces capacity.
    // Forbid writes only while strictly over the limit. At equality those units remain usable.
    @Inject(method = {"insert", "insertForMigration", "getRemainingItemCount"}, at = @At("HEAD"), cancellable = true, require = 0)
    private void mekenthalpy$blockOverCapacity(CallbackInfoReturnable<Long> result) {
        if (Holding.canEnchantAe2Cell(cellStack) && getUsedBytes() > getTotalBytes()) result.setReturnValue(0L);
    }

    @ModifyReturnValue(method = "getTotalBytes()J", at = @At("RETURN"))
    private long mekenthalpy$expandStorageBytes(long bytes) {
        return Holding.canEnchantAe2Cell(cellStack) ? Holding.capacity(cellStack, bytes) : bytes;
    }
}
