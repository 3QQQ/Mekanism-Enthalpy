package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.rafaellopes.compactfusiontweaks.client.GuiCompactNaquadahTab$Page", remap = false)
abstract class CompactNaquadahPageLocaleMixin {
    @WrapOperation(method = "getDescription", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"), require = 0)
    private MutableComponent mekenthalpy$translatePage(String title, Operation<MutableComponent> original) {
        return switch (title) {
            case "Heat" -> Component.translatable("reactor.mekanismgenerators.heat");
            case "Fuel" -> Component.translatable("reactor.mekanismgenerators.fuel");
            case "Stats" -> Component.translatable("reactor.mekanismgenerators.stats");
            default -> original.call(title);
        };
    }
}
