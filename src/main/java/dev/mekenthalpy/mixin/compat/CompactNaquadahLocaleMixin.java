package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "com.rafaellopes.compactfusiontweaks.client.GuiCompactNaquadah", remap = false)
abstract class CompactNaquadahLocaleMixin {
    @Unique private static final String mekenthalpy$PREFIX = "gui.mekenthalpy.compact_naquadah.";
    @Unique private static final String mekenthalpy$LITERAL = "Lnet/minecraft/network/chat/Component;literal(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;";

    @ModifyVariable(method = "drawLine", at = @At("HEAD"), argsOnly = true, require = 0)
    private String mekenthalpy$translateReadout(String original) {
        int separator = original.indexOf(':');
        String label = separator < 0 ? original : original.substring(0, separator);
        String key = switch (label) {
            case "Formed" -> "formed";
            case "Burning Rate" -> "burn_rate";
            case "Injection Rate" -> "injection_rate";
            case "Edit Rate" -> "edit_rate";
            case "Plasma" -> separator < 0 ? "plasma" : "plasma_temperature";
            case "Casing" -> separator < 0 ? "casing" : "casing_temperature";
            case "Energy" -> "energy";
            case "Air-Cooled" -> "air_cooled";
            case "Water-Cooled" -> "water_cooled";
            case "Min. Inject Rate" -> "minimum_injection";
            case "Ignition Temp" -> "ignition_temperature";
            case "Max Output" -> "maximum_output";
            case "Current Output" -> "current_output";
            case "Water Use" -> "water_use";
            case "Steam" -> "steam";
            case "Producing" -> "producing";
            default -> null;
        };
        if (key == null) return original;
        String translation = mekenthalpy$PREFIX + key;
        if (separator < 0 || key.equals("edit_rate")) return I18n.get(translation);
        return I18n.get(translation, original.substring(separator + 1).stripLeading());
    }

    @WrapOperation(method = "addGuiElements", at = @At(value = "INVOKE", target = mekenthalpy$LITERAL), require = 0)
    private MutableComponent mekenthalpy$translateApplyButton(String text, Operation<MutableComponent> original) {
        return text.equals("Set") ? Component.translatable(mekenthalpy$PREFIX + "set") : original.call(text);
    }

    @WrapOperation(method = "lambda$addGuiElements$0", at = @At(value = "INVOKE", target = mekenthalpy$LITERAL), require = 0)
    private MutableComponent mekenthalpy$translatePowerTooltip(String text, Operation<MutableComponent> original) {
        return text.strip().equals("Producing:") ? Component.translatable(mekenthalpy$PREFIX + "producing_label") : original.call(text);
    }
}
