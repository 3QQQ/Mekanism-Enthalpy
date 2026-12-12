package dev.mekenthalpy.client;

import cofh.core.client.gui.ContainerScreenCoFH;
import cofh.core.client.gui.element.ElementEnergyStorage;
import cofh.core.client.gui.element.ElementScaled;
import cofh.core.client.gui.element.ElementSlot;
import cofh.core.client.gui.element.ElementXpStorage;
import cofh.core.client.gui.element.panel.AugmentPanel;
import cofh.core.client.gui.element.panel.ConfigPanel;
import cofh.core.client.gui.element.panel.PanelBase;
import cofh.core.client.gui.element.panel.RSControlPanel;
import cofh.core.client.gui.element.panel.ResourcePanel;
import cofh.core.client.gui.element.panel.SecurityPanel;
import cofh.core.util.helpers.GuiHelper;
import cofh.lib.common.energy.EnergyStorageCoFH;
import cofh.lib.common.fluid.FluidStorageCoFH;
import cofh.lib.common.inventory.SlotCoFH;
import cofh.lib.common.xp.XpStorage;
import com.mojang.math.Axis;
import dev.mekenthalpy.factory.FactoryControls;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class ThermalFactoryScreen extends ContainerScreenCoFH<RedstoneFactoryMenu> {
    private static final int TEMPLATE_WIDTH = 176;
    private static final int INVENTORY_TOP = 73;
    private static final int INVENTORY_HEIGHT = 93;
    private static final int HEADER_HEIGHT = 15;
    private static final int PROGRESS_LENGTH = 24;
    private static final int PROGRESS_THICKNESS = 16;
    private static final ResourceLocation SORT_ICON = new ResourceLocation("mekanism", "gui/sorting.png");

    private final EnergyStorageCoFH energy;
    private final String machine;
    private final XpStorage experience = new XpStorage(RedstoneFactoryTile.XP_CAPACITY);
    private final List<ElementScaled> progress = new ArrayList<>();
    private final List<FluidStorageCoFH> gauges = new ArrayList<>();
    private boolean hasTemplate;
    private ElementEnergyStorage energyMeter;
    private ElementXpStorage xpMeter;
    private ElementSlot chargeFrame;
    private ElementSlot catalystFrame;

    private ThermalFactoryScreen(RedstoneFactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = menu.panelWidth();
        imageHeight = menu.panelHeight();
        inventoryLabelX = menu.inventoryX();
        inventoryLabelY = menu.inventoryLabelY();
        drawTitle = false;
        drawInventory = false;
        energy = new EnergyStorageCoFH(menu.variant().capacity());
        boolean sieve = menu.variant().process() == dev.mekenthalpy.factory.RedstoneFactoryBlock.Process.WET_SIEVING;
        machine = sieve ? "centrifuge" : menu.variant().process().machine();
        texture = new ResourceLocation("thermal", "textures/gui/container/" + machine + ".png");
        if (ThermalEndpoints.available()) {
            info = GuiHelper.generatePanelInfo(sieve ? "info.mekenthalpy.wet_sieve" : "info.thermal.machine_" + machine);
        }
    }

    static void register() {
        MenuScreens.register(RedstoneFactoryMenu.TYPE.get(), ThermalFactoryScreen::new);
    }

    @Override
    public void init() {
        super.init();
        hasTemplate = minecraft.getResourceManager().getResource(texture).isPresent();
        FactorySidebarControls sidebars = ThermalEndpoints.available() ? addStockSidebars() : null;
        for (var slot : menu.slots) {
            if (menu.thermalUpgrades().isUpgradeSlot(slot) || menu.stockAugments().contains(slot)
                    || hasTemplate && slot.container instanceof Inventory) {
                continue;
            }
            var element = GuiHelper.createSlot(this, slot.x, slot.y);
            if (slot == menu.chargeSlot()) {
                chargeFrame = element;
            } else if (slot == menu.catalystSlot()) {
                catalystFrame = element;
            }
            if (!(slot.container instanceof Inventory) && slot != menu.chargeSlot()) {
                int role = menu.fluidRole(slot);
                boolean input = role >= 0 ? role < menu.variant().outputTankStart() : slot.index <= (menu.catalystSlot() == null
                        ? menu.variant().feedSlots() - 1 : menu.catalystSlot().index);
                String underlay = input ? "input_underlay_slot" : "output_underlay_slot";
                element.setUnderlayTexture("cofh_core:textures/gui/elements/" + underlay + ".png",
                        () -> sidebars == null || (input ? sidebars.hasInputSide() : sidebars.hasOutputSide()));
            }
            addElement(element);
        }
        energyMeter = GuiHelper.createDefaultEnergyStorage(this, menu.railX(), menu.energyY(), energy,
                16, menu.energyHeight(), 32, 64);
        addElement(energyMeter.setClearStorage(() -> {
            sendControl(FactoryControls.CLEAR_ENERGY_BUTTON);
            return true;
        }));
        xpMeter = GuiHelper.createDefaultXpStorage(this, menu.railX(), menu.xpY(), experience);
        xpMeter.setClaimStorage(() -> {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0);
            return true;
        });
        addElement(xpMeter.setVisible(() -> menu.xp() > 0));

        gauges.clear();
        if (menu.variant().hasFluidTanks()) {
            for (int tank = 0; tank < menu.variant().tankCount(); tank++) {
                var gauge = new FluidStorageCoFH(1);
                gauges.add(gauge);
                int x = menu.tankX(tank);
                int y = menu.tankY();
                boolean tall = menu.tallTanks();
                if (sidebars == null) {
                    addElement(tall ? GuiHelper.createLargeFluidStorage(this, x, y, gauge)
                            : GuiHelper.createMediumFluidStorage(this, x, y, gauge));
                } else if (tank < menu.variant().outputTankStart()) {
                    addElement(tall ? GuiHelper.createLargeInputFluidStorage(this, x, y, gauge, sidebars)
                            : GuiHelper.createMediumInputFluidStorage(this, x, y, gauge, sidebars));
                } else {
                    addElement(tall ? GuiHelper.createLargeOutputFluidStorage(this, x, y, gauge, sidebars)
                            : GuiHelper.createMediumOutputFluidStorage(this, x, y, gauge, sidebars));
                }
            }
        }
        progress.clear();
        for (int lane = 0; lane < menu.lines(); lane++) {
            int line = lane;
            progress.add(GuiHelper.createDefaultProgress(this, 0, 0, GuiHelper.PROG_ARROW_RIGHT,
                    () -> menu.progress(line) * PROGRESS_LENGTH / 1000));
        }
        ((MekUpgradePage.Host) (Object) this).mekenthalpy$addUpgradePage();
    }

    private FactorySidebarControls addStockSidebars() {
        var sidebars = new FactorySidebarControls(menu, this::sendControl);
        addPanel(new SecurityPanel(this, sidebars, player.getUUID()));
        if (!menu.stockAugments().isEmpty()) {
            var slots = menu.stockAugments().stream().map(SlotCoFH.class::cast).toList();
            addPanel(new AugmentPanel(this, slots::size, slots));
        }
        addPanel(new RSControlPanel(this, sidebars));
        addPanel(new ConfigPanel(this, sidebars, sidebars, sidebars::getFacing).allowFacingConfig(true)
                .addConditionals(sidebars.sideIcons(this, machine)));
        addPanel(new ResourcePanel(this)
                .setResource(GuiHelper.ICON_ENERGY, "info.cofh.energy", false)
                .setCurrent(menu::currentUse, "info.cofh.energy_use", "info.cofh.unit_rf_t")
                .setMax(menu::maximumUse, "info.cofh.energy_max_use", "info.cofh.unit_rf_t")
                .setEfficiency(menu::efficiency));
        if (menu.variant().feedRows() > 0) {
            addPanel(new SortingPanel());
        }
        return sidebars;
    }

    private final class SortingPanel extends PanelBase {
        private SortingPanel() {
            super(ThermalFactoryScreen.this, LEFT);
            maxHeight = minHeight;
            maxWidth = minWidth;
        }

        @Override
        public void toggleOpen() {
            sendControl(menu.sorting() ? FactoryControls.SORTING_OFF_BUTTON : FactoryControls.SORTING_ON_BUTTON);
        }

        @Override
        protected void drawBackground(GuiGraphics graphics) {
            backgroundColor = menu.sorting() ? 0x73AF76 : 0x959A9D;
            super.drawBackground(graphics);
        }

        @Override
        protected void drawForeground(GuiGraphics graphics) {
            graphics.blit(SORT_ICON, sideOffset() + 1, 3, 16, 16, 0, 0, 18, 18, 18, 18);
        }

        @Override
        public void addTooltip(List<Component> tooltip, int mouseX, int mouseY) {
            tooltip.add(Component.translatable(menu.sorting()
                    ? "menu.mekenthalpy.factory_sorting_on" : "menu.mekenthalpy.factory_sorting_off"));
        }
    }

    private void sendControl(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private void updateRailElements() {
        energyMeter.setPosition(menu.railX(), menu.energyY()).setSize(16, menu.energyHeight());
        xpMeter.setPosition(menu.railX(), menu.xpY());
        chargeFrame.setPosition(menu.chargeSlot().x - 1, menu.chargeSlot().y - 1);
        if (catalystFrame != null) {
            catalystFrame.setPosition(menu.catalystSlot().x - 1, menu.catalystSlot().y - 1);
        }
    }

    private float progressScale() {
        return menu.variant().hasFluidTanks() ? .625F : .5F;
    }

    private int progressTop() {
        return menu.progressY() + 1;
    }

    private int progressThickness() {
        return Math.round(PROGRESS_THICKNESS * progressScale());
    }

    private int progressRight(int lane) {
        return menu.laneX(lane) + 8 + progressThickness() / 2;
    }

    public Optional<Rect2i> progressAreaAt(double mouseX, double mouseY) {
        int top = progressTop();
        int length = Math.round(PROGRESS_LENGTH * progressScale());
        if (mouseY < top || mouseY >= top + length || !menu.getCarried().isEmpty()) {
            return Optional.empty();
        }
        var upgradePage = (MekUpgradePage.Host) (Object) this;
        if (upgradePage.mekenthalpy$overUpgradePage((int) Math.floor(leftPos + mouseX), (int) Math.floor(topPos + mouseY))) {
            return Optional.empty();
        }
        int thickness = progressThickness();
        for (int lane = 0; lane < menu.lines(); lane++) {
            int right = progressRight(lane);
            if (mouseX >= right - thickness && mouseX < right) {
                return Optional.of(new Rect2i(right - thickness, top, thickness, length));
            }
        }
        return Optional.empty();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        updateRailElements();
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateRailElements();
        int natural = (width - imageWidth) / 2;
        int left = 0;
        int right = 0;
        for (var panel : getPanelBounds()) {
            if (panel.getWidth() > 0) {
                left = Math.max(left, leftPos - panel.getX());
                right = Math.max(right, panel.getX() + panel.getWidth() - leftPos - imageWidth);
            }
        }
        int room = width - imageWidth;
        if (left + right <= room) {
            leftPos = Math.max(left, Math.min(natural, room - right));
        } else if (right > 22 && left <= 22) {
            leftPos = Math.max(0, room - right);
        } else if (left > 22 && right <= 22) {
            leftPos = Math.min(left, Math.max(0, room));
        } else {
            leftPos = natural;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        if (hasTemplate) {
            int inventoryTop = imageHeight - INVENTORY_HEIGHT;
            drawTemplateBand(graphics, 0, 0, HEADER_HEIGHT, HEADER_HEIGHT);
            drawTemplateBand(graphics, HEADER_HEIGHT, HEADER_HEIGHT - 1, inventoryTop - HEADER_HEIGHT, 1);
            drawTemplateBand(graphics, inventoryTop, INVENTORY_TOP, INVENTORY_HEIGHT, INVENTORY_HEIGHT);
        } else {
            RedstoneFactoryScreen.drawFrame(graphics, leftPos, topPos, imageWidth, imageHeight);
        }
        energy.setCapacity(menu.energyCapacity());
        energy.setEnergyStored(menu.energy());
        experience.setXpStored(menu.xp());
        var stored = menu.tankContents();
        for (int tank = 0; tank < stored.size(); tank++) {
            gauges.get(tank).setCapacity(stored.get(tank).capacity());
            gauges.get(tank).setFluidStack(stored.get(tank).fluid().copy());
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(leftPos, topPos, 0);
        drawPanels(graphics, false);
        boolean fluidFactory = menu.variant().hasFluidTanks();
        if (menu.variant().hasFluidInput()) {
            drawFeedLine(graphics, !stored.isEmpty() && !stored.get(0).fluid().isEmpty());
        }
        int outlet = menu.variant().outputTankStart();
        if (fluidFactory && menu.variant().outputsPerLine() == 0 && outlet < menu.variant().tankCount()) {
            drawCollectionLine(graphics, outlet, stored.size() > outlet && !stored.get(outlet).fluid().isEmpty());
        }
        drawElements(graphics, false);
        var charge = menu.chargeSlot();
        if (!charge.hasItem()) {
            graphics.blit(GuiHelper.ICON_ENERGY, charge.x + 2, charge.y + 2, 12, 12, 0, 0, 16, 16, 16, 16);
        }
        float scale = progressScale();
        for (int lane = 0; lane < progress.size(); lane++) {
            pose.pushPose();
            pose.translate(progressRight(lane), progressTop(), 0);
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            pose.scale(scale, scale, 1);
            progress.get(lane).drawBackground(graphics, mouseX, mouseY);
            pose.popPose();
        }
        var glyph = switch (menu.variant().process()) {
            case PULVERIZING -> GuiHelper.SCALE_CRUSH;
            case SAWING -> GuiHelper.SCALE_SAW;
            default -> GuiHelper.SCALE_FLAME;
        };
        boolean working = java.util.stream.IntStream.range(0, menu.lines()).anyMatch(lane -> menu.progress(lane) > 0);
        graphics.blit(glyph, menu.railX(), menu.flameY(), 16, menu.flameHeight(), working ? 16 : 0, 0,
                16, 16, 32, 16);
        pose.popPose();
    }

    private void drawFeedLine(GuiGraphics graphics, boolean supplied) {
        int y = menu.progressY() - 8;
        int first = menu.laneX(0) + 8;
        int tank = menu.tankX(0);
        int line = supplied ? 0xFF637F93 : 0xFF929292;
        graphics.fill(first, y, tank, y + 2, line);
        for (int lane = 0; lane < menu.lines(); lane++) {
            int center = menu.laneX(lane) + 8;
            graphics.fill(center, y + 2, center + 1, menu.progressY() + 3, line);
            graphics.fill(center - 1, y, center + 2, y + 3, line);
        }
    }

    private void drawCollectionLine(GuiGraphics graphics, int outlet, boolean filled) {
        int y = menu.outputY() - 4;
        int start = menu.laneX(0) + 8;
        int tank = menu.tankX(outlet);
        int color = filled ? 0xFF9A785A : 0xFF929292;
        graphics.fill(start, y, tank - 2, y + 2, color);
        graphics.fill(tank - 3, y - 3, tank - 1, y + 2, color);
        graphics.fill(tank - 2, y - 3, tank, y - 1, color);
    }

    // Keep the machine frame and player inventory from the installed Thermal texture, expanding the blank gutters.
    private void drawTemplateBand(GuiGraphics graphics, int y, int sourceY, int height, int sourceHeight) {
        int gutter = (imageWidth - TEMPLATE_WIDTH) / 2;
        int top = topPos + y;
        if (gutter == 0) {
            graphics.blit(texture, leftPos, top, TEMPLATE_WIDTH, height, 0, sourceY, TEMPLATE_WIDTH, sourceHeight, 256, 256);
            return;
        }
        int edge = 4;
        int center = TEMPLATE_WIDTH - 2 * edge;
        int rightEdge = TEMPLATE_WIDTH - edge;
        graphics.blit(texture, leftPos, top, edge, height, 0, sourceY, edge, sourceHeight, 256, 256);
        graphics.blit(texture, leftPos + edge, top, gutter, height, edge, sourceY, 1, sourceHeight, 256, 256);
        graphics.blit(texture, leftPos + edge + gutter, top, center, height, edge, sourceY, center, sourceHeight, 256, 256);
        graphics.blit(texture, leftPos + rightEdge + gutter, top, gutter, height, rightEdge - 1, sourceY, 1, sourceHeight, 256, 256);
        graphics.blit(texture, leftPos + rightEdge + 2 * gutter, top, edge, height, rightEdge, sourceY, edge, sourceHeight, 256, 256);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        RedstoneFactoryScreen.drawFactoryTitle(graphics, font, title, imageWidth);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        if (menu.variant().process() == Process.INDUCTION) {
            var label = Component.translatable("menu.mekenthalpy.factory_catalyst_short");
            graphics.drawString(font, label, menu.railX() + 8 - font.width(label) / 2,
                    menu.catalystY() - 14, 0x404040, false);
        }
        if (menu.variant().hasFluidTanks()) {
            int firstOut = menu.variant().outputTankStart();
            int tankLabelY = menu.tankY() - 10;
            if (menu.variant().hasFluidInput()) {
                var title = Component.translatable("menu.mekenthalpy.factory_fluid_input");
                graphics.drawString(font, title, menu.tankX(0) + (18 - font.width(title)) / 2, tankLabelY, 0x404040, false);
            }
            if (firstOut < menu.variant().tankCount()) {
                var title = Component.translatable("menu.mekenthalpy.factory_fluid_output");
                int lastOut = menu.variant().tankCount() - 1;
                int x = (menu.tankX(firstOut) + menu.tankX(lastOut) + 18 - font.width(title)) / 2;
                graphics.drawString(font, title, x, tankLabelY, 0x404040, false);
            }
        }
        if (menu.catalystSlot() != null && !((MekUpgradePage.Host) (Object) this).mekenthalpy$coveredByUpgradePage(menu.catalystSlot())) {
            RedstoneFactoryScreen.drawCatalystCount(graphics, font, menu);
        }
        super.renderLabels(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        var upgradePage = (MekUpgradePage.Host) (Object) this;
        if (hoveredSlot == menu.chargeSlot() && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()
                && !upgradePage.mekenthalpy$overUpgradePage(mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy.factory_charge_slot"), mouseX, mouseY);
            return;
        }
        if (hoveredSlot == menu.catalystSlot() && hoveredSlot != null && menu.getCarried().isEmpty()
                && !((MekUpgradePage.Host) (Object) this).mekenthalpy$overUpgradePage(mouseX, mouseY)) {
            RedstoneFactoryScreen.drawCatalystTooltip(graphics, font, menu, mouseX, mouseY);
            return;
        }
        super.renderTooltip(graphics, mouseX, mouseY);
    }
}
