package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.ColdFormerBlocks;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ColdFormerScreen extends FactoryProcessingScreen<ColdFormerTile> {
    public ColdFormerScreen(MekanismTileContainer<ColdFormerTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.COLD_FORMING);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ColdFormerBlocks.MENU.get(), ColdFormerScreen::new);
        event.register(ColdFormerBlocks.FACTORY_MENU.get(), ColdFormerScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
            addFactoryFluidTank(0, tile.liquid(), Component.translatable("menu.mekenthalpy.fluid_in"));
        } else {
            addSinglePower(tile.energy());
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) () -> tile.scaledProgress(0), ProgressType.BAR, this,
                    SingleMachineLayout.PROGRESS_X, SingleMachineLayout.PROGRESS_Y));
            addSingleFluidGauge(tile::liquid, SingleMachineLayout.LEFT_X);
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }
}
