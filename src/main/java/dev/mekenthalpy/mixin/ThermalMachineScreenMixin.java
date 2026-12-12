package dev.mekenthalpy.mixin;

import dev.mekenthalpy.client.MekUpgradePage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.client.gui.MachineScreen", remap = false)
abstract class ThermalMachineScreenMixin {
    @Inject(method = {"init", "m_7856_"}, at = @At("TAIL"))
    private void mekenthalpy$addSeparateUpgradeTab(CallbackInfo callback) {
        ((MekUpgradePage.Host) (Object) this).mekenthalpy$addUpgradePage();
    }
}
