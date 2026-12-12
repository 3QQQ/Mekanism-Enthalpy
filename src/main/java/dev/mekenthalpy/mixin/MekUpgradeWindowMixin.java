package dev.mekenthalpy.mixin;

import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import mekanism.client.gui.element.scroll.GuiUpgradeScrollList;
import mekanism.client.gui.element.window.GuiUpgradeWindow;
import mekanism.common.network.PacketHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiUpgradeWindow.class, remap = false)
abstract class MekUpgradeWindowMixin {
    @Shadow @Final private GuiUpgradeScrollList scrollList;

    // Only genuine MEK menus use the tile tracking channel. The CoFH menu already syncs its slots and counts.
    @Redirect(method = {"<init>", "close"}, at = @At(value = "INVOKE",
            target = "Lmekanism/common/network/PacketHandler;sendToServer(Ljava/lang/Object;)V"), require = 2)
    private void mekenthalpy$trackNativeMenu(PacketHandler handler, Object packet) {
        if (!(((GuiUpgradeWindow) (Object) this).gui() instanceof ThermalUpgradeMenu.Window)) {
            handler.sendToServer(packet);
        }
    }

    @Inject(method = "lambda$new$2", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$uninstallFromThermal(CallbackInfo callback) {
        if (((GuiUpgradeWindow) (Object) this).gui() instanceof ThermalUpgradeMenu.Window page) {
            if (scrollList.hasSelection()) {
                page.uninstall(scrollList.getSelection(), Screen.hasShiftDown());
            }
            callback.cancel();
        }
    }
}
