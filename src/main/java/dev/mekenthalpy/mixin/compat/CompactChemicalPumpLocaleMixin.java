package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.rafaellopes.compactfusiontweaks.client.GuiSimulatedAdvancedChemicalPump", remap = false)
abstract class CompactChemicalPumpLocaleMixin {
    @WrapOperation(method = "lambda$addGuiElements$4", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"), require = 0)
    private MutableComponent mekenthalpy$translatePumpReadouts(String text, Operation<MutableComponent> original) {
        String converting = "Converting: ";
        String using = "Using: ";
        if (text.startsWith(converting)) return Component.translatable("gui.mekenthalpy.compact_pump.converting", text.substring(converting.length()));
        if (text.startsWith(using)) return Component.translatable("gui.mekenthalpy.compact_pump.energy_use", text.substring(using.length()));
        return original.call(text);
    }
}
