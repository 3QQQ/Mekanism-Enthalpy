package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class WorkbenchScreen extends GuiConfigurableTile<WorkbenchTile, MekanismTileContainer<WorkbenchTile>> {
    private FluidTankGauge fillGauge;

    public WorkbenchScreen(MekanismTileContainer<WorkbenchTile> menu, Inventory owner, Component title) {
        super(menu, owner, title);
        dynamicSlots = true;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(WorkbenchBlocks.MENU.get(), WorkbenchScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
        if (tile.tinker()) {
            fillGauge = addRenderableWidget(new FluidTankGauge(tile::fluid, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 124, 18));
            updateMode();
            addRenderableWidget(new Control(WorkbenchMenu.MODE, 54, 57, 64, "", "mode"));
            addRenderableWidget(new Control(WorkbenchMenu.INSTALL_COMPONENT, 13, 44, 16, "+", "install_component"));
            addRenderableWidget(new Control(WorkbenchMenu.REMOVE_COMPONENT, 30, 44, 16, "−", "remove_component"));
            addRenderableWidget(new Control(WorkbenchMenu.INSTALL_SOCKET, 124, 41, 16, "+", "install_socket"));
            addRenderableWidget(new Control(WorkbenchMenu.REMOVE_SOCKET, 141, 41, 16, "−", "remove_socket"));
            addRenderableWidget(new Control(WorkbenchMenu.PREVIOUS, 124, 58, 16, "‹", "previous_socket"));
            addRenderableWidget(new Control(WorkbenchMenu.NEXT, 141, 58, 16, "›", "next_socket"));
            addRenderableWidget(new EditFilterControl());
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateMode();
    }

    private void updateMode() {
        if (fillGauge != null) {
            fillGauge.visible = !tile.augmentMode();
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        if (tile.tinker() && tile.augmentMode() && menu instanceof WorkbenchMenu workbench) {
            part(graphics, 20, 22, -1);
            part(graphics, 131, 20, workbench.socket());
        }
        super.drawForegroundText(graphics, mouseX, mouseY);
    }

    private void part(GuiGraphics graphics, int x, int y, int socket) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF596772);
        graphics.fill(x, y, x + 16, y + 16, 0xFF9FAFB9);
        graphics.renderItem(tile.installedPart(socket), x, y);
    }

    private final class EditFilterControl extends GuiElement {
        EditFilterControl() {
            super(WorkbenchScreen.this, 130, 19, 18, 18, Component.empty());
        }

        private boolean available() {
            return tile.augmentMode() && menu instanceof WorkbenchMenu workbench
                    && tile.installedPart(workbench.socket()).getItem() instanceof IngressFilterItem;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            setTooltip(available() ? Tooltip.create(Component.translatable("menu.mekenthalpy.ingress.edit")) : null);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 1 || !available() || !isMouseOverCheckWindows(mouseX, mouseY)
                    || currentlyQuickCrafting() || minecraft == null || minecraft.gameMode == null) {
                return false;
            }
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, WorkbenchMenu.EDIT_FILTER);
            return true;
        }
    }

    private final class Control extends GuiElement {
        private final int action;
        private final String symbol;
        private final String name;

        Control(int action, int x, int y, int width, String symbol, String name) {
            super(WorkbenchScreen.this, x, y, width, 14, Component.empty());
            this.action = action;
            this.symbol = symbol;
            this.name = name;
        }

        private boolean shown() {
            return action == WorkbenchMenu.MODE || tile.augmentMode();
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (shown()) {
                graphics.fill(relativeX, relativeY, relativeX + width, relativeY + height, 0xFF576771);
                graphics.fill(relativeX + 1, relativeY + 1, relativeX + width - 1, relativeY + height - 1,
                        isMouseOver(mouseX, mouseY) ? 0xFFCDD7DD : 0xFFB0BAC0);
            }
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            if (shown()) {
                Component label = action == WorkbenchMenu.MODE
                        ? label(tile.augmentMode() ? "augments" : "refill") : Component.literal(symbol);
                graphics.drawString(font, label, relativeX + (width - font.width(label)) / 2, relativeY + 3, 0xFF273038, false);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            if (!shown()) {
                clearTooltip();
            } else if (action >= WorkbenchMenu.INSTALL_SOCKET && menu instanceof WorkbenchMenu workbench) {
                setTooltip(Tooltip.create(label(name, workbench.socket() + 1)));
            } else {
                setTooltip(Tooltip.create(label(name)));
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (shown() && !currentlyQuickCrafting() && minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
            }
        }
    }

    private static Component label(String key, Object... params) {
        return Component.translatable("menu.mekenthalpy.workbench." + key, params);
    }
}
