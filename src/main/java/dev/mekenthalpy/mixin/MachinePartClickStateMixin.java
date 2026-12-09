package dev.mekenthalpy.mixin;

import dev.mekenthalpy.client.MachineAugmentWindow;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(AbstractContainerScreen.class)
abstract class MachinePartClickStateMixin implements MachineAugmentWindow.SocketClickState {
    @Shadow
    private Slot lastClickSlot;
    @Shadow
    private boolean doubleclick;
    @Shadow
    private boolean skipNextRelease;

    @Override
    public void mekenthalpy$consumeSocketClick() {
        // This widget handles the press itself. The preceding inventory click cannot start a vanilla double-click.
        lastClickSlot = null;
        doubleclick = false;
        skipNextRelease = true;
    }
}
