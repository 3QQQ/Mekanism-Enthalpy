package dev.mekenthalpy.client;

import dev.mekenthalpy.machine.EnthalpyConfigurableTile;
import dev.mekenthalpy.machine.FactoryGridLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.GuiUtils.TilingDirection;
import mekanism.client.gui.element.bar.GuiFluidBar;
import mekanism.client.gui.element.bar.GuiTankBar.TankInfoProvider;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.client.gui.element.tab.GuiRedstoneControlTab;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.MekanismLang;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.ISideConfiguration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import mekanism.common.util.text.TextUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;

abstract class FactoryProcessingScreen<TILE extends TileEntityMekanism & ISideConfiguration>
        extends GuiConfigurableTile<TILE, MekanismTileContainer<TILE>> {
    private static final int INVENTORY_WIDTH = 9 * 18;
    private static final int SHARED_METER_WIDTH = 92;
    private static final int LOWER_TAB_INSET = 29;

    protected final boolean factory;
    private final int lines;
    private final FactoryGridLayout layout;
    private final List<FluidPort> fluidPorts = new ArrayList<>();
    private SharedFluidPort sharedFluidPort;

    protected FactoryProcessingScreen(MekanismTileContainer<TILE> menu, Inventory inventory, Component title, int lines, FactoryGridLayout layout) {
        super(menu, inventory, title);
        this.lines = lines;
        this.layout = layout;
        factory = lines > 1;
        dynamicSlots = true;
        titleLabelY = 4;
        if (factory) {
            imageWidth = FactoryGridLayout.width(lines);
            imageHeight += layout.inventoryOffset;
            inventoryLabelX += FactoryGridLayout.inventoryXOffset(lines);
            inventoryLabelY += layout.inventoryOffset;
        }
    }

    @Override
    protected void init() {
        super.init();
        if (factory) {
            for (var child : children()) {
                if (child instanceof GuiEnergyTab energy) {
                    energy.move(0, imageHeight - LOWER_TAB_INSET - energy.getRelativeY());
                } else if (child instanceof GuiRedstoneControlTab redstone) {
                    redstone.move(0, imageHeight - LOWER_TAB_INSET - redstone.getRelativeY());
                }
            }
        }
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        fluidPorts.clear();
        sharedFluidPort = null;
        if (tile instanceof EnthalpyConfigurableTile machine && machine.supportsAutoSorting()) {
            addRenderableWidget(new FactorySortingTab(this, machine, menu));
        }
        if (factory) {
            for (int i = 0; i < lines; i++) {
                int line = i;
                int x = FactoryGridLayout.processX(line, lines);
                addRenderableWidget(new GuiProgress(() -> laneProgress(line), ProgressType.DOWN, this,
                        x + 4, layout.progressY) {
                    @Override
                    public void updateTooltip(int mouseX, int mouseY) {
                        setTooltip(Tooltip.create(laneTooltip(line)));
                    }
                });
            }
        }
    }

    protected final void addFactoryPower(IEnergyContainer energy) {
        addRenderableWidget(new GuiVerticalPowerBar(this, energy, imageWidth - 12, 16 + FactoryGridLayout.HEADER_INSET, layout.powerBarHeight));
    }

    protected final void addSingleFluidGauge(Supplier<IExtendedFluidTank> tank) {
        addRenderableWidget(new FluidTankGauge(tank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 20, 18));
    }

    protected final void addFluidPort(Component label, int totalPorts, IntFunction<IExtendedFluidTank> tank) {
        List<IExtendedFluidTank> tanks = new ArrayList<>(lines);
        for (int line = 0; line < lines; line++) {
            tanks.add(tank.apply(line));
        }
        addFluidPort(label, totalPorts, tanks);
    }

    protected final void addFluidPort(Component label, int totalPorts, List<IExtendedFluidTank> tanks) {
        int width = (fluidDockRight() - inventoryLabelX - 11 - (totalPorts - 1) * 5) / totalPorts;
        int x = inventoryLabelX + 11 + fluidPorts.size() * (width + 5);
        fluidPorts.add(new FluidPort(label, x, width));
        addRenderableWidget(new CombinedFluidBar(new CombinedFluidPort(label, tanks), x, dockY() + portBarY(totalPorts), width));
    }

    protected final void addSharedFluidPort(IExtendedFluidTank tank) {
        addSharedFluidPort(tank, false);
    }

    protected final void addSharedFluidRow(IExtendedFluidTank tank) {
        addSharedFluidPort(tank, true);
    }

    private void addSharedFluidPort(IExtendedFluidTank tank, boolean separateRow) {
        // Align the meter's outer frame with the inventory slot frames.
        int left = separateRow ? inventoryLabelX - 1 : fluidDockRight() - SHARED_METER_WIDTH - 3;
        int barOffset = separateRow ? 11 : 9;
        int contentWidth = separateRow ? INVENTORY_WIDTH - 2 : SHARED_METER_WIDTH;
        sharedFluidPort = new SharedFluidPort(left, separateRow);
        addRenderableWidget(new GuiFluidBar(this, GuiFluidBar.getProvider(tank, tile.getFluidTanks(null)),
                left + barOffset, dockY(), contentWidth - barOffset, 5, true));
    }

    private int dockY() {
        return layout.fluidY;
    }

    protected int fluidDockRight() {
        return inventoryLabelX + INVENTORY_WIDTH;
    }

    private static int portBarY(int ports) {
        return ports == 1 ? 5 : 13;
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        if (!factory) {
            drawSingleMachine(graphics);
        } else if (sharedFluidPort == null) {
            if (fluidPorts.isEmpty()) {
                if (showLaneNumbers()) {
                    for (int line = 0; line < lines; line++) {
                        String number = Integer.toString(line + 1);
                        int x = FactoryGridLayout.processX(line, lines) + 8 - font.width(number) / 2;
                        graphics.drawString(font, number, x, 17, titleTextColor(), false);
                    }
                }
            } else {
                FluidTankGauge.drawLiquidMarker(graphics, inventoryLabelX + 4, dockY() + portBarY(fluidPorts.size()) - 1);
                if (fluidPorts.size() > 1) {
                    for (FluidPort port : fluidPorts) {
                        Component label = port.name();
                        if (font.width(label) > port.width()) {
                            label = Component.literal(font.substrByWidth(label, port.width() - font.width("…")).getString() + "…");
                        }
                        graphics.drawString(font, label, port.x(), dockY() + 2, titleTextColor(), false);
                    }
                }
            }
        }
        if (sharedFluidPort != null) {
            FluidTankGauge.drawLiquidMarker(graphics, sharedFluidPort.left() + 3, dockY() - 1);
        }
        if (sharedFluidPort == null || sharedFluidPort.separateRow()) {
            renderInventoryText(graphics);
        } else {
            renderInventoryText(graphics, sharedFluidPort.left() - 2);
        }
        super.drawForegroundText(graphics, mouseX, mouseY);
    }

    private Component laneTooltip(int lane) {
        int progress = Mth.floor(100 * Mth.clamp(laneProgress(lane), 0, 1));
        var percentage = Component.translatable("menu.mekenthalpy.percent", progress);
        var text = sharedFluidPort != null || !fluidPorts.isEmpty() || !showLaneNumbers() ? percentage
                : Component.translatable("menu.mekenthalpy.lane_number", lane + 1).append(" · ").append(percentage);
        Component status = laneStatus(lane);
        if (!status.equals(Component.empty())) {
            text.append("\n").append(status);
        }
        return text;
    }

    protected abstract double laneProgress(int line);

    protected boolean showLaneNumbers() {
        return true;
    }

    protected Component laneStatus(int line) {
        return Component.empty();
    }

    protected void drawSingleMachine(GuiGraphics graphics) {
    }

    private record SharedFluidPort(int left, boolean separateRow) {
    }

    private record FluidPort(Component name, int x, int width) {
    }

    private final class CombinedFluidBar extends GuiFluidBar {
        private final CombinedFluidPort port;

        private CombinedFluidBar(CombinedFluidPort port, int x, int y, int width) {
            super(FactoryProcessingScreen.this, port, x, y, width, 5, true);
            this.port = port;
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            setTooltip(Tooltip.create(port.getTooltip()));
        }

        @Override
        protected void renderBarOverlay(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks, double level) {
            int capacity = port.capacity();
            if (capacity <= 0) {
                return;
            }
            int used = 0;
            int start = 0;
            for (FluidStack stack : port.contents()) {
                used += stack.getAmount();
                int end = Math.min(width - 2, (int) ((long) used * (width - 2) / capacity));
                if (end > start) {
                    applyRenderColor(graphics, stack);
                    drawTiledSprite(graphics, relativeX + 1 + start, relativeY + 1, height - 2,
                            end - start, height - 2, getIcon(stack), TilingDirection.DOWN_RIGHT);
                    MekanismRenderer.resetColor(graphics);
                    start = end;
                }
            }
        }

        @Override
        public Optional<?> getIngredient(double mouseX, double mouseY) {
            var contents = port.contents();
            return contents.size() == 1 ? Optional.of(contents.getFirst()) : Optional.empty();
        }
    }

    private record CombinedFluidPort(Component name, List<IExtendedFluidTank> tanks) implements TankInfoProvider<FluidStack> {
        @Override
        public FluidStack getStack() {
            for (var tank : tanks) {
                if (!tank.isEmpty()) {
                    return tank.getFluid();
                }
            }
            return FluidStack.EMPTY;
        }

        @Override
        public int getTankIndex() {
            return -1;
        }

        @Override
        public Component getTooltip() {
            var info = name.copy();
            var contents = contents();
            if (contents.isEmpty()) {
                return info.append("\n").append(MekanismLang.EMPTY.translate());
            }
            for (var fluid : contents) {
                info.append("\n").append(MekanismLang.GENERIC_STORED_MB.translate(fluid, TextUtils.format(fluid.getAmount())));
            }
            return info;
        }

        @Override
        public double getLevel() {
            int capacity = capacity();
            return capacity == 0 ? 0 : (double) tanks.stream().mapToInt(IExtendedFluidTank::getFluidAmount).sum() / capacity;
        }

        private int capacity() {
            return tanks.stream().mapToInt(IExtendedFluidTank::getCapacity).sum();
        }

        private List<FluidStack> contents() {
            var stacks = new ArrayList<FluidStack>();
            for (var tank : tanks) {
                var fluid = tank.getFluid();
                if (fluid.isEmpty()) {
                    continue;
                }
                var stored = stacks.stream().filter(stack -> FluidStack.isSameFluidSameComponents(stack, fluid)).findFirst().orElse(null);
                if (stored == null) {
                    stacks.add(fluid.copy());
                } else {
                    stored.grow(fluid.getAmount());
                }
            }
            return stacks;
        }
    }
}
