package dev.mekenthalpy.client;

import java.util.List;
import java.util.function.Supplier;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiFluidGauge;
import net.minecraft.client.gui.GuiGraphics;

final class FluidTankGauge extends GuiFluidGauge {
    private static final int MARKER_OUTLINE = 0xFF123D49;
    private static final int MARKER_FILL = 0xFF8DE9F1;

    FluidTankGauge(Supplier<IExtendedFluidTank> tank, Supplier<List<IExtendedFluidTank>> tanks,
                   GaugeType size, IGuiWrapper gui, int x, int y) {
        super(tank, tanks, size, gui, x, y);
    }

    @Override
    public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawBackground(graphics, mouseX, mouseY, partialTicks);
        int x = getRelativeX() + getWidth() / 2;
        int y = getRelativeY() + 3;
        drawLiquidMarker(graphics, x, y);
    }

    static void drawLiquidMarker(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y, x + 2, y + 2, MARKER_OUTLINE);
        graphics.fill(x - 2, y + 2, x + 3, y + 3, MARKER_OUTLINE);
        graphics.fill(x - 3, y + 3, x + 4, y + 6, MARKER_OUTLINE);
        graphics.fill(x - 2, y + 6, x + 3, y + 7, MARKER_OUTLINE);
        graphics.fill(x, y + 1, x + 1, y + 2, MARKER_FILL);
        graphics.fill(x - 1, y + 2, x + 2, y + 3, MARKER_FILL);
        graphics.fill(x - 2, y + 3, x + 3, y + 5, MARKER_FILL);
        graphics.fill(x - 1, y + 5, x + 2, y + 6, MARKER_FILL);
    }
}
