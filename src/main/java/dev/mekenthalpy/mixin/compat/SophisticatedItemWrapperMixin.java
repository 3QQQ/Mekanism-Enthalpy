package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.item.StackStorageWrapper", remap = false)
abstract class SophisticatedItemWrapperMixin {
    @Shadow private ItemStack storageStack;

    @Inject(method = "setStorageStack", at = @At("RETURN"))
    private void mekenthalpy$applyItemEnchantments(CallbackInfo ci) {
        var wrapper = (SophisticatedHolding.Wrapper) this;
        wrapper.mekenthalpy$bindHolding(() -> storageStack.is(SophisticatedHolding.CONTAINERS)
                ? storageStack.getEnchantments() : ItemEnchantments.EMPTY);
        wrapper.mekenthalpy$refreshHoldingLimit();
    }
}
