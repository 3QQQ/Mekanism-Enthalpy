package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import mekanism.api.text.ILangEntry;
import mekanism.common.block.prefab.BlockBase;
import net.minecraft.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = BlockBase.class, remap = false)
abstract class CustomMachineDescriptionLocaleMixin {
    @ModifyReturnValue(method = "getDescription", at = @At("RETURN"))
    private ILangEntry mekenthalpy$translateGeneratedDescription(ILangEntry description) {
        if (description == null || !description.getClass().getName().startsWith("com.kaliumstudios.mekanismcustommachines.impl.pipeline.")) {
            return description;
        }
        var block = (BlockBase<?>) (Object) this;
        var id = BuiltInRegistries.BLOCK.getKey(block);
        var language = Language.getInstance();
        String process = description.getTranslationKey();
        if (!process.equals(id.getPath().replace('_', ' ')) || language.has(process)) return description;
        String key = Util.makeDescriptionId("description", id);
        return language.has(key) ? () -> key : block::getDescriptionId;
    }
}
