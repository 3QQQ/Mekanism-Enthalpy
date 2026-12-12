package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.client.gui.GuiMekanismTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "mekanism.generators.client.gui.GuiBioGenerator", remap = false)
abstract class BioGeneratorScreenMixin {
    @ModifyExpressionValue(method = "lambda$addGuiElements$1", at = @At(value = "INVOKE",
            target = "Lmekanism/common/config/value/CachedLongValue;get()J"))
    private long mekenthalpy$showActualFuelProduction(long nominal) {
        var gui = (GuiMekanismTile<?, ?>) (Object) this;
        return ((NativeGenerator.BioFuel) gui.getTileEntity()).mekenthalpy$lastBioProduction();
    }
}
