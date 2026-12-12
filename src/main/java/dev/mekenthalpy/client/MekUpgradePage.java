package dev.mekenthalpy.client;

import cofh.core.client.gui.IGuiAccess;
import cofh.core.client.gui.element.panel.PanelBase;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalUpgradeHost;
import dev.mekenthalpy.menu.ThermalUpgradeMenu;
import dev.mekenthalpy.menu.ThermalUpgradeMenu.State;
import java.util.List;
import mekanism.api.Upgrade;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.window.GuiUpgradeWindow;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.registries.MekanismContainerTypes;
import mekanism.common.util.MekanismUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Hosts MEK's actual upgrade window inside a CoFH screen. The player keeps the Thermal menu. */
public final class MekUpgradePage extends GuiMekanism<MekUpgradePage.WindowMenu> implements ThermalUpgradeMenu.Window {
    private static final Component TITLE = Component.translatable("menu.mekenthalpy.thermal_mek_upgrades");
    private static final ResourceLocation TAB = MekanismUtils.getResource(MekanismUtils.ResourceType.GUI, "upgrade.png");

    private final AbstractContainerScreen<?> screen;
    private final AbstractContainerMenu thermalMenu;
    private final State state;
    private GuiUpgradeWindow window;
    private Tab tab;

    public MekUpgradePage(AbstractContainerScreen<?> screen, State state, Inventory inventory) {
        super(new WindowMenu(screen.getMenu().containerId, inventory, state), inventory, TITLE);
        this.screen = screen;
        this.state = state;
        thermalMenu = screen.getMenu();
        minecraft = Minecraft.getInstance();
        font = minecraft.font;
        imageWidth = screen.getXSize();
        imageHeight = screen.getYSize();
        align();
    }

    private void align() {
        int left = screen.getGuiLeft();
        int top = screen.getGuiTop();
        if (window != null && (left != leftPos || top != topPos)) {
            window.resize(leftPos, topPos, left, top);
        }
        leftPos = left;
        topPos = top;
    }

    public Tab tab(IGuiAccess gui, Runnable consumeRelease) {
        tab = new Tab(gui, consumeRelease);
        return tab;
    }

    public boolean open() {
        return window != null;
    }

    public boolean contains(double x, double y) {
        return open() && window.isMouseOver(x + leftPos, y + topPos);
    }

    public boolean covers(Slot slot) {
        return open() && slot.x < window.getRelativeX() + window.getWidth() && slot.x + 16 > window.getRelativeX()
                && slot.y < window.getRelativeY() + window.getHeight() && slot.y + 16 > window.getRelativeY();
    }

    public void close() {
        if (window != null) {
            window.close();
        }
    }

    @Override
    public void setSelectedWindow(SelectedWindowData selected) {
        // The real CoFH container tracks the open flag separately for each viewer.
        send(State.OPEN);
    }

    @Override
    protected void lastWindowRemoved() {
        window = null;
        tab.setOpen(false);
        send(State.CLOSE);
    }

    private void send(int button) {
        if (minecraft.player != null && minecraft.gameMode != null && minecraft.player.containerMenu == thermalMenu) {
            state.handleButton(minecraft.player, button);
            minecraft.gameMode.handleInventoryButtonClick(thermalMenu.containerId, button);
        }
    }

    @Override
    public void uninstall(Upgrade upgrade, boolean all) {
        for (int i = 0; i < state.supported(); i++) {
            if (MachineParts.thermalUpgrade(i) == upgrade) {
                send(State.REMOVE + i * 2 + (all ? 1 : 0));
                return;
            }
        }
    }

    @Override
    public ItemStack getCarriedItem() {
        return thermalMenu.getCarried();
    }

    @Override
    public boolean slotClicked(Slot slot, int button) {
        if (open() && state.isUpgradeSlot(slot) && (button == 0 || button == 1)
                && minecraft.player != null && minecraft.gameMode != null && minecraft.player.containerMenu == thermalMenu) {
            minecraft.gameMode.handleInventoryMouseClick(thermalMenu.containerId, slot.index, button,
                    Screen.hasShiftDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP, minecraft.player);
            return true;
        }
        return false;
    }

    public void click(double x, double y, int button) {
        window.mouseClickedNested(x + leftPos, y + topPos, button);
    }

    public void release(double x, double y) {
        if (open()) {
            window.onRelease(x, y);
        }
    }

    public void drag(double x, double y, double dx, double dy) {
        if (open()) {
            window.onDrag(x, y, dx, dy);
        }
    }

    public void scroll(double x, double y, double delta) {
        window.mouseScrolled(x, y, delta);
    }

    public void draw(GuiGraphics graphics, int mouseX, int mouseY) {
        if (!open()) {
            return;
        }
        align();
        state.input().updateRenderInfo(state.input().getItem(), false, null);
        state.output().updateRenderInfo(state.output().getItem(), false, null);
        var pose = graphics.pose();
        pose.pushPose();
        window.onRenderForeground(graphics, mouseX + leftPos, mouseY + topPos, 180, 180);
        pose.popPose();
    }

    public void tooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        window.renderToolTip(graphics, mouseX, mouseY);
        if (overSlot(state.input(), mouseX, mouseY)) {
            slotTooltip(graphics, state.input(), "menu.mekenthalpy.thermal_upgrade_input", mouseX, mouseY);
        } else if (overSlot(state.output(), mouseX, mouseY)) {
            slotTooltip(graphics, state.output(), "menu.mekenthalpy.thermal_upgrade_output", mouseX, mouseY);
        }
    }

    private boolean overSlot(VirtualInventoryContainerSlot slot, int mouseX, int mouseY) {
        int x = mouseX - leftPos - slot.getActualX();
        int y = mouseY - topPos - slot.getActualY();
        return x >= 0 && x < 16 && y >= 0 && y < 16;
    }

    private void slotTooltip(GuiGraphics graphics, Slot slot, String hint, int x, int y) {
        if (slot.hasItem()) {
            renderItemTooltip(graphics, slot.getItem(), x, y);
        } else {
            displayTooltips(graphics, x, y, Component.translatable(hint));
        }
    }

    public interface Host {
        void mekenthalpy$addUpgradePage();
        boolean mekenthalpy$overUpgradePage(int mouseX, int mouseY);
        boolean mekenthalpy$coveredByUpgradePage(Slot slot);
    }

    public final class Tab extends PanelBase {
        private final Runnable consumeRelease;

        private Tab(IGuiAccess gui, Runnable consumeRelease) {
            super(gui, RIGHT);
            this.consumeRelease = consumeRelease;
            backgroundColor = 0x307B9A;
            maxHeight = minHeight;
            maxWidth = minWidth;
        }

        private void setOpen(boolean value) {
            open = value;
            fullyOpen = value;
        }

        @Override
        public void toggleOpen() {
            if (open) {
                MekUpgradePage.this.close();
            } else {
                align();
                window = new GuiUpgradeWindow(MekUpgradePage.this, imageWidth / 2 - 78, 15, state.host());
                setOpen(true);
                addWindow(window);
            }
            consumeRelease.run();
        }

        @Override
        protected void drawForeground(GuiGraphics graphics) {
            graphics.blit(TAB, sideOffset() + 1, 2, 0, 0, 18, 18, 18, 18);
        }

        @Override
        public void addTooltip(List<Component> tooltip, int mouseX, int mouseY) {
            tooltip.add(TITLE);
        }
    }

    // GuiUpgradeWindow requires a MekanismTileContainer. Its two virtual slots are the same
    // objects already indexed in the real menu, so this view never binds a second inventory.
    static final class WindowMenu extends MekanismTileContainer<ThermalUpgradeHost> {
        private final State state;

        private WindowMenu(int id, Inventory inventory, State state) {
            super(MekanismContainerTypes.ENERGIZED_SMELTER, id, inventory, state.host());
            this.state = state;
        }

        @Override protected void addContainerTrackers() { }
        @Override protected void addSlotsAndOpen() { }
        @Override public VirtualInventoryContainerSlot getUpgradeSlot() { return state.input(); }
        @Override public VirtualInventoryContainerSlot getUpgradeOutputSlot() { return state.output(); }
    }
}
