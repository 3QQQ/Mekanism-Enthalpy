package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Read the final long limit after the ECO bridge initialized it. Never multiply its int fallback or type limit. */
@Pseudo
@Mixin(targets = "com.wintercogs.ae2omnicells.common.me.AEUniversalCellInventory", remap = false)
abstract class OmniInventoryHoldingMixin {
    @Shadow @Final private ItemStack itemStack;
    @Shadow @Final private long totalBytesEff;
    @Shadow private long usedBytesCached;

    @Inject(method = "insert", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$blockOverCapacity(CallbackInfoReturnable<Long> result) {
        if (usedBytesCached > totalBytesEff && Holding.canEnchantAe2Cell(itemStack)
                && usedBytesCached > Holding.capacity(itemStack, totalBytesEff)) result.setReturnValue(0L);
    }

    @ModifyExpressionValue(method = {"freeBytes()J", "computeEqualDistributionCap(J)J"},
            at = @At(value = "FIELD", target = "Lcom/wintercogs/ae2omnicells/common/me/AEUniversalCellInventory;totalBytesEff:J"))
    private long mekenthalpy$actualLimit(long original) {
        return Holding.canEnchantAe2Cell(itemStack) ? Holding.capacity(itemStack, original) : original;
    }

    // Only the indicator sees this comparison value. setUsedBytes and the inventory retain the real count.
    @ModifyArg(method = "updateItemTooltipState()V", index = 2, at = @At(value = "INVOKE",
            target = "Lcom/wintercogs/ae2omnicells/common/me/IAEUniversalCell;setCellState(Lnet/minecraft/world/item/ItemStack;Lcom/wintercogs/ae2omnicells/common/me/IAEUniversalCell;JI)V"))
    private long mekenthalpy$fullIndicator(long used) {
        return used >= totalBytesEff && totalBytesEff > 1 && Holding.canEnchantAe2Cell(itemStack)
                && used < Holding.capacity(itemStack, totalBytesEff) ? totalBytesEff - 1 : used;
    }
}
