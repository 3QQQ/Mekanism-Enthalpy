package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.SingleMachineLayout;
import dev.mekenthalpy.machine.WetSieveBlocks;
import dev.mekenthalpy.machine.WetSieveTile;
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
public final class WetSieveScreen extends FactoryProcessingScreen<WetSieveTile> {
    public WetSieveScreen(MekanismTileContainer<WetSieveTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.SAWING);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(WetSieveBlocks.MENU.get(), WetSieveScreen::new);
        event.register(WetSieveBlocks.FACTORY_MENU.get(), WetSieveScreen::new);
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
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::scaledProgress, ProgressType.BAR, this,
                    SingleMachineLayout.PROGRESS_X, SingleMachineLayout.PROGRESS_Y));
            addSingleFluidGauge(tile::liquid, SingleMachineLayout.LEFT_X);
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

}
