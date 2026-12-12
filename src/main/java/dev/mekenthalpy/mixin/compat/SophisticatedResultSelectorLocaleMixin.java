package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.client.gui.controls.LargeResultSelector", remap = false)
abstract class SophisticatedResultSelectorLocaleMixin {
    @WrapOperation(method = "<clinit>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"), require = 0)
    private static MutableComponent mekenthalpy$translateSearchTooltip(String text, Operation<MutableComponent> original) {
        return text.equals("Filter outputs by name") ? Component.translatable("gui.mekenthalpy.sophisticated.filter_outputs") : original.call(text);
    }
}
