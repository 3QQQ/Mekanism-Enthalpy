package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.FluidTransposerBlocks;
import dev.mekenthalpy.machine.FluidTransposerTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class FluidTransposerScreen extends FactoryProcessingScreen<FluidTransposerTile> {
    public FluidTransposerScreen(MekanismTileContainer<FluidTransposerTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.FLUID_TRANSPOSING);
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(FluidTransposerBlocks.MENU.get(), FluidTransposerScreen::new);
        event.register(FluidTransposerBlocks.FACTORY_MENU.get(), FluidTransposerScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
            addFactoryFluidTank(0, tile::inputTank, Component.translatable("menu.mekenthalpy.fluid_in"));
            addFactoryFluidTank(1, tile::outputTank, Component.translatable("menu.mekenthalpy.fluid_out"));
        } else {
            addRenderableWidget(new FluidTankGauge(tile::inputTank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 14, 18));
            addRenderableWidget(new FluidTankGauge(tile::outputTank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 137, 18));
            addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::scaledProgress, ProgressType.BAR, this, 72, 37) {
                @Override
                public void updateTooltip(int mouseX, int mouseY) {
                    if (tile.mode() == 0) {
                        super.updateTooltip(mouseX, mouseY);
                        return;
                    }
                    String amount = tile.mode() == FluidTransposerTile.INFUSION ? "input_mb" : "output_mb";
                    setTooltip(Tooltip.create(laneStatus(0).copy().append("\n").append(
                            Component.translatable("menu.mekenthalpy.transposer_" + amount, tile.fluidAmount()))));
                }
            });
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected Component laneStatus(int line) {
        return switch (tile.mode(line)) {
            case FluidTransposerTile.INFUSION -> Component.translatable("menu.mekenthalpy."
                    + (tile.metered(line) ? "transposer_metered_infusion" : "transposer_infusion"));
            case FluidTransposerTile.EXTRACTION -> Component.translatable("menu.mekenthalpy.transposer_extraction");
            default -> Component.empty();
        };
    }

}
