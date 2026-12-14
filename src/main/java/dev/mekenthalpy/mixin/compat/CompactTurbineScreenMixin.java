package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.client.gui.GuiMekanismTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.button.GuiGasMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.CompactMekanismMachines.client.gui.GuiCompactIndustrialTurbine", remap = false)
abstract class CompactTurbineScreenMixin {
    @Inject(method = "addGuiElements", at = @At("TAIL"))
    private void mekenthalpy$alignTurbineControls(CallbackInfo callback) {
        var gui = (GuiMekanismTile<?, ?>) (Object) this;
        GuiVerticalPowerBar first = null;
        for (var child : gui.children()) {
            if (child instanceof GuiGasMode mode) {
                // Align the toggle with the inventory edge. In 0.2.0 it extends into the right-hand tab.
                int offset = gui.getXSize() - 7 - mode.getRelativeRight();
                if (offset < 0) mode.move(offset, 0);
            } else if (child instanceof GuiVerticalPowerBar bar) {
                // 0.2.0 registers two views of one buffer one pixel apart. Retain the native container gauge.
                if (first != null && first.getRelativeX() == bar.getRelativeX()
                        && Math.abs(first.getRelativeY() - bar.getRelativeY()) == 1) {
                    first.visible = false;
                    first.active = false;
                }
                first = bar;
            }
        }
    }

    // The energy tab estimates production from MEK blade settings independently of the main screen.
    @ModifyArg(method = "lambda$addGuiElements$3", at = @At(value = "INVOKE",
            target = "Lmekanism/common/util/text/EnergyDisplay;of(J)Lmekanism/common/util/text/EnergyDisplay;"), index = 0)
    private long mekenthalpy$showMeteredProduction(long nominal) {
        var gui = (GuiMekanismTile<?, ?>) (Object) this;
        return ((NativeGenerator.SteamTurbine) gui.getTileEntity()).getProductionRate();
    }
}
