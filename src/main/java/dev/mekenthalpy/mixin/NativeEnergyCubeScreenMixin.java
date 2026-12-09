package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeCubeEnergy;
import mekanism.client.gui.GuiEnergyCube;
import mekanism.client.gui.GuiMekanismTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = GuiEnergyCube.class, targets = "com.jerry.mekextras.client.gui.GuiExtraEnergyCube", remap = false)
abstract class NativeEnergyCubeScreenMixin {
    @ModifyExpressionValue(method = "lambda$addGuiElements$0", at = {
            @At(value = "INVOKE", target = "Lmekanism/common/tier/EnergyCubeTier;getOutput()J"),
            @At(value = "INVOKE", target = "Lcom/jerry/mekextras/common/tier/ECTier;getOutput()J")})
    private long mekenthalpy$showEffectiveOutput(long nativeRate) {
        var cube = ((GuiMekanismTile<?, ?>) (Object) this).getTileEntity();
        return MekanismMachineSupport.energy(cube) instanceof NativeCubeEnergy coil ? coil.outputRate(nativeRate) : nativeRate;
    }
}
