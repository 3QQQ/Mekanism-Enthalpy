package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.rafaellopes.compactfusiontweaks.client.GuiCompactNaquadah$1", remap = false)
abstract class CompactNaquadahFuelTooltipLocaleMixin {
    @WrapOperation(method = "getTooltipText", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"), require = 0)
    private MutableComponent mekenthalpy$translateFuelTooltip(String text, Operation<MutableComponent> original) {
        String prefix = "Internally mixed: ";
        return text.startsWith(prefix) ? Component.translatable("gui.mekenthalpy.compact_naquadah.internal_fuel", text.substring(prefix.length()))
                : original.call(text);
    }
}
