package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.minecraft.world.item.ItemStack;
import net.p3pp3rf1y.sophisticatedstorage.block.TankTier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.item.TankBlockItem", remap = false)
abstract class SophisticatedTankTooltipMixin {
    @WrapOperation(method = "appendHoverText", at = @At(value = "INVOKE",
            target = "Lnet/p3pp3rf1y/sophisticatedstorage/block/TankTier;capacity(ID)I"))
    private int mekenthalpy$showCapacityOfEmptyTank(TankTier tier, int height, double nativeMultiplier, Operation<Integer> original,
                                                     @Local(argsOnly = true) ItemStack stack) {
        double multiplier = stack.is(SophisticatedHolding.TANKS) ? Holding.capacityMultiplier(stack.getEnchantments()) : 1;
        return original.call(tier, height, nativeMultiplier * multiplier);
    }
}
