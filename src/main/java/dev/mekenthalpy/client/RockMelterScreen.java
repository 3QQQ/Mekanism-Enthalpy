package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.progress.GuiProgress;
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
public final class RockMelterScreen extends FactoryProcessingScreen<RockMelterTile> {
    public RockMelterScreen(MekanismTileContainer<RockMelterTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.FLUID_OUTPUT);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(RockMelterBlocks.MENU.get(), RockMelterScreen::new);
        event.register(RockMelterBlocks.FACTORY_MENU.get(), RockMelterScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
            addFluidPort(Component.translatable("menu.mekenthalpy.fluid_out"), 1, tile::outputTank);
        } else {
            addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
            addRenderableWidget(new FluidTankGauge(() -> tile.outputTank(0), () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 110, 18));
            addRenderableWidget(new GuiProgress(() -> tile.scaledProgress(0), ProgressType.BAR, this, 72, 35));
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected Component laneStatus(int line) {
        return tile.recoveredHeat(line) ? Component.translatable("menu.mekenthalpy.melter_warm") : Component.empty();
    }

    @Override
    protected void drawSingleMachine(GuiGraphics graphics) {
        if (tile.recoveredHeat(0)) {
            graphics.drawString(font, laneStatus(0), 47, 61, 0x85421C, false);
        }
    }
}
