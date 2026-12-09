package dev.mekenthalpy.mixin;

import dev.mekenthalpy.client.MachineAugmentWindow;
import dev.mekenthalpy.menu.MachineAugmentControl;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiMekanismTile;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.tab.GuiSecurityTab;
import mekanism.client.gui.element.tab.window.GuiUpgradeWindowTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GuiMekanismTile.class, remap = false)
abstract class MachineAugmentScreenMixin extends GuiMekanism<MekanismTileContainer<?>> {
    protected MachineAugmentScreenMixin(MekanismTileContainer<?> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Inject(method = "addGenericTabs", at = @At("TAIL"))
    private void mekenthalpy$addPartsTab(CallbackInfo callback) {
        var menu = getMenu();
        var parts = ((MachineAugmentControl.MenuView) menu).mekenthalpy$parts();
        if (parts != null) {
            var occupied = children().stream().filter(element -> element instanceof GuiUpgradeWindowTab || element instanceof GuiSecurityTab)
                    .map(element -> ((GuiElement) element).getRelativeY()).toList();
            int row = 6;
            while (occupied.contains(row)) {
                row += 28;
            }
            addRenderableWidget(MachineAugmentWindow.tab(this, menu, parts, row));
        }
    }
}
