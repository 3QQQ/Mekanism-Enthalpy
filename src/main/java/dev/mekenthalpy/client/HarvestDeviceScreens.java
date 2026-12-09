package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.AquaticEntanglerTile;
import dev.mekenthalpy.machine.HarvestDeviceBlocks;
import dev.mekenthalpy.machine.HiveHopperTile;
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
public final class HarvestDeviceScreens {
    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(HarvestDeviceBlocks.HIVE_MENU.get(), HiveScreen::new);
        event.register(HarvestDeviceBlocks.FISHER_MENU.get(), FisherScreen::new);
    }

    private static final class HiveScreen extends GuiConfigurableTile<HiveHopperTile, MekanismTileContainer<HiveHopperTile>> {
        private HiveScreen(MekanismTileContainer<HiveHopperTile> menu, Inventory player, Component title) {
            super(menu, player, title);
            dynamicSlots = true;
        }

        @Override
        protected void addGuiElements() {
            super.addGuiElements();
            addRenderableWidget(new FluidTankGauge(tile::tank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 50, 19));
        }

        @Override
        protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
            renderTitleText(graphics);
            renderInventoryText(graphics);
            super.drawForegroundText(graphics, mouseX, mouseY);
        }
    }

    private static final class FisherScreen extends GuiConfigurableTile<AquaticEntanglerTile, MekanismTileContainer<AquaticEntanglerTile>> {
        private FisherScreen(MekanismTileContainer<AquaticEntanglerTile> menu, Inventory player, Component title) {
            super(menu, player, title);
            dynamicSlots = true;
        }

        @Override
        protected void addGuiElements() {
            super.addGuiElements();
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::progress, ProgressType.BAR, this, 62, 38));
        }

        @Override
        protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
            renderTitleText(graphics);
            renderInventoryText(graphics);
            super.drawForegroundText(graphics, mouseX, mouseY);
        }
    }
}
