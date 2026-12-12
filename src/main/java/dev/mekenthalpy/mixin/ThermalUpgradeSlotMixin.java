package dev.mekenthalpy.mixin;

import dev.mekenthalpy.client.MekUpgradePage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AbstractContainerScreen.class, remap = false)
abstract class ThermalUpgradeSlotMixin {
    @Inject(method = {"renderSlot", "m_280092_"}, at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$hideSlotsBehindUpgradePage(GuiGraphics graphics, Slot slot, CallbackInfo callback) {
        if ((Object) this instanceof MekUpgradePage.Host host && host.mekenthalpy$coveredByUpgradePage(slot)) {
            callback.cancel();
        }
    }

}
