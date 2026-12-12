package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.client.gui.GuiMekanismTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.client.gui.GuiGasGenerator",
        "com.jerry.meklg.client.gui.generator.GuiLargeGasGenerator"}, remap = false)
abstract class GasGeneratorScreenMixin {
    @ModifyExpressionValue(method = "lambda$addGuiElements$0", at = @At(value = "INVOKE",
            target = "Lmekanism/api/math/MathUtils;clampToLong(D)J"))
    private long mekenthalpy$showActualEtheneProduction(long nominal) {
        var gui = (GuiMekanismTile<?, ?>) (Object) this;
        long actual = ((NativeGenerator.Gas) gui.getTileEntity()).mekenthalpy$lastEfficientGasProduction();
        return actual < 0 ? nominal : actual;
    }
}
