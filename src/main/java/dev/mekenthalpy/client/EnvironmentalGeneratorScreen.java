package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.EnvironmentalGeneratorBlocks;
import dev.mekenthalpy.machine.EnvironmentalGeneratorTile;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class EnvironmentalGeneratorScreen extends GuiConfigurableTile<EnvironmentalGeneratorTile, MekanismTileContainer<EnvironmentalGeneratorTile>> {
    public EnvironmentalGeneratorScreen(MekanismTileContainer<EnvironmentalGeneratorTile> menu, Inventory playerItems, Component title) {
        super(menu, playerItems, title);
        dynamicSlots = true;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(EnvironmentalGeneratorBlocks.MENU.get(), EnvironmentalGeneratorScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        if (tile.isWater()) {
            addRenderableWidget(new FluidTankGauge(tile::tank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 78, 19));
        } else {
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::progress, ProgressType.BAR, this, 73, 37));
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
