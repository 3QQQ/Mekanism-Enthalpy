package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.BatchComposterTile;
import dev.mekenthalpy.machine.FarmingDeviceBlocks;
import dev.mekenthalpy.machine.SoilInfuserTile;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class FarmingDeviceScreens {
    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(FarmingDeviceBlocks.COMPOSTER_MENU.get(), ComposterScreen::new);
        event.register(FarmingDeviceBlocks.SOIL_MENU.get(), SoilScreen::new);
    }

    private static final class ComposterScreen extends GuiConfigurableTile<BatchComposterTile, MekanismTileContainer<BatchComposterTile>> {
        private ComposterScreen(MekanismTileContainer<BatchComposterTile> menu, Inventory player, Component title) {
            super(menu, player, title);
            dynamicSlots = true;
        }

        @Override
        protected void addGuiElements() {
            super.addGuiElements();
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::progress, ProgressType.BAR, this, 91, 38));
        }

        @Override
        protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
            renderTitleText(graphics);
            renderInventoryText(graphics);
            super.drawForegroundText(graphics, mouseX, mouseY);
        }
    }

    private static final class SoilScreen extends GuiConfigurableTile<SoilInfuserTile, MekanismTileContainer<SoilInfuserTile>> {
        private SoilScreen(MekanismTileContainer<SoilInfuserTile> menu, Inventory player, Component title) {
            super(menu, player, title);
            dynamicSlots = true;
        }

        @Override
        protected void addGuiElements() {
            super.addGuiElements();
            addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
            addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
        }

        @Override
        protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
            renderTitleText(graphics);
            renderInventoryText(graphics);
            super.drawForegroundText(graphics, mouseX, mouseY);
        }
    }
}
