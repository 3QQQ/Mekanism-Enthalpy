package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.math.FloatingLong;
import mekanism.client.gui.GuiEnergyCube;
import mekanism.client.gui.GuiMekanismTile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(value = GuiEnergyCube.class, targets = "com.jerry.mekanism_extras.client.gui.ExtraGuiEnergyCube", remap = false)
abstract class MekCubeOutputScreenMixin {
    @ModifyArg(method = "lambda$addGuiElements$0", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lmekanism/common/util/text/EnergyDisplay;of(Lmekanism/api/math/FloatingLong;)Lmekanism/common/util/text/EnergyDisplay;"))
    private FloatingLong mekenthalpy$showOutput(FloatingLong nativeOutput) {
        return MekComponentHost.outputRate(((GuiMekanismTile<?, ?>) (Object) this).getTileEntity(), nativeOutput);
    }
}
