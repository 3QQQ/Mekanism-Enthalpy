package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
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
public final class CombustionDynamoScreen extends GuiConfigurableTile<CombustionDynamoTile, MekanismTileContainer<CombustionDynamoTile>> {
    public CombustionDynamoScreen(MekanismTileContainer<CombustionDynamoTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        dynamicSlots = true;
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(CombustionDynamoBlocks.MENU.get(), CombustionDynamoScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), SingleMachineLayout.POWER_X, SingleMachineLayout.POWER_Y));
        addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::flameLevel, ProgressType.FLAME, this,
                SingleMachineLayout.CENTER_X + 1, SingleMachineLayout.MIDDLE_Y + 1));
        if (tile.usesFluid()) {
            addRenderableWidget(new FluidTankGauge(tile::fuelTank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this,
                    SingleMachineLayout.INPUT_X - 1, SingleMachineLayout.TANK_Y));
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
