package dev.mekenthalpy.mixin;

import cofh.core.client.gui.IGuiAccess;
import cofh.core.client.gui.element.panel.PanelBase;
import dev.mekenthalpy.client.MekUpgradePage;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "cofh.core.client.gui.ContainerScreenCoFH", remap = false)
abstract class CofhUpgradeScreenMixin extends AbstractContainerScreen<AbstractContainerMenu> implements MekUpgradePage.Host {
    @Shadow protected int mX;
    @Shadow protected int mY;
    @Shadow protected abstract <T> T addPanel(PanelBase panel);
    @Unique private MekUpgradePage mekenthalpy$upgradePage;
    @Unique private boolean mekenthalpy$usedPress;

    protected CofhUpgradeScreenMixin(AbstractContainerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void mekenthalpy$addUpgradePage() {
        if (!(menu instanceof ThermalUpgradeMenu host) || host.thermalUpgrades() == null) {
            return;
        }
        if (mekenthalpy$upgradePage != null) {
            mekenthalpy$upgradePage.close();
        }
        mekenthalpy$upgradePage = new MekUpgradePage(this, host.thermalUpgrades(), minecraft.player.getInventory());
        addPanel(mekenthalpy$upgradePage.tab((IGuiAccess) (Object) this, () -> mekenthalpy$usedPress = true));
    }

    @Override
    public boolean mekenthalpy$overUpgradePage(int mouseX, int mouseY) {
        return mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.contains(mouseX - leftPos, mouseY - topPos);
    }

    @Override
    public boolean mekenthalpy$coveredByUpgradePage(Slot slot) {
        return mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.covers(slot);
    }

    @Inject(method = {"renderLabels", "m_280003_"}, at = @At("TAIL"))
    private void mekenthalpy$renderUpgradePage(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo callback) {
        if (mekenthalpy$upgradePage != null) {
            mekenthalpy$upgradePage.draw(graphics, mX, mY);
        }
    }

    @Inject(method = {"mouseClicked", "m_6375_"}, at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$upgradePagePress(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> callback) {
        mekenthalpy$usedPress = false;
        if (mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.contains(mouseX - leftPos, mouseY - topPos)) {
            mekenthalpy$usedPress = true;
            mekenthalpy$upgradePage.click(mouseX - leftPos, mouseY - topPos, button);
            callback.setReturnValue(true);
        }
    }

    @Inject(method = {"mouseReleased", "m_6348_"}, at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$upgradePageRelease(double mouseX, double mouseY, int button, CallbackInfoReturnable<Boolean> callback) {
        if (mekenthalpy$usedPress) {
            mekenthalpy$upgradePage.release(mouseX, mouseY);
            mekenthalpy$usedPress = false;
            callback.setReturnValue(true);
        }
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (mekenthalpy$usedPress && mekenthalpy$upgradePage != null) {
            mekenthalpy$upgradePage.drag(x, y, dx, dy);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Inject(method = {"mouseScrolled", "m_6050_"}, at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$scrollUpgradePage(double x, double y, double delta, CallbackInfoReturnable<Boolean> callback) {
        if (mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.contains(x - leftPos, y - topPos)) {
            mekenthalpy$upgradePage.scroll(x, y, delta);
            callback.setReturnValue(true);
        }
    }

    @Inject(method = {"keyPressed", "m_7933_"}, at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$closeUpgradePage(int key, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> callback) {
        if (key == GLFW.GLFW_KEY_ESCAPE && mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.open()) {
            mekenthalpy$upgradePage.close();
            callback.setReturnValue(true);
        }
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (mekenthalpy$overUpgradePage(mouseX, mouseY)) {
            if (menu.getCarried().isEmpty()) {
                mekenthalpy$upgradePage.tooltip(graphics, mouseX, mouseY);
            }
        } else {
            super.renderTooltip(graphics, mouseX, mouseY);
        }
    }

    @Inject(method = "drawTooltip", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$hideCoveredElementTooltip(GuiGraphics graphics, CallbackInfo callback) {
        if (mekenthalpy$upgradePage != null && mekenthalpy$upgradePage.contains(mX, mY)) {
            callback.cancel();
        }
    }
}
