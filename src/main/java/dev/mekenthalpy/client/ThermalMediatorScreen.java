package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.ThermalMediatorBlock;
import dev.mekenthalpy.machine.ThermalMediatorTile;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.tab.GuiHeatTab;
import mekanism.common.MekanismLang;
import mekanism.common.util.MekanismUtils;
import mekanism.common.util.UnitDisplayUtils.TemperatureUnit;
import java.util.List;
import mekanism.client.gui.element.GuiInnerScreen;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ThermalMediatorScreen extends GuiConfigurableTile<ThermalMediatorTile, MekanismTileContainer<ThermalMediatorTile>> {
    public ThermalMediatorScreen(MekanismTileContainer<ThermalMediatorTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        dynamicSlots = true;
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ThermalMediatorBlock.MENU.get(), ThermalMediatorScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiHeatTab(this, () -> java.util.List.of(
                MekanismLang.TEMPERATURE.translate(MekanismUtils.getTemperatureDisplay(tile.temperature(), TemperatureUnit.KELVIN, true)),
                Component.translatable("menu.mekenthalpy.mediator_dose", tile.dose()))));
        addRenderableWidget(new FluidTankGauge(tile::coolant, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this,
                SingleMachineLayout.LEFT_X - 1, SingleMachineLayout.TANK_Y).setLabel(Component.translatable("menu.mekenthalpy.coolant")));
        addRenderableWidget(new GuiInnerScreen(this, SingleMachineLayout.INPUT_X, SingleMachineLayout.TANK_Y,
                SingleMachineLayout.POWER_X - SingleMachineLayout.INPUT_X - 4, 48, () -> List.of(
                Component.translatable("menu.mekenthalpy.mediator_targets", tile.neighbours()),
                Component.translatable("menu.mekenthalpy.mediator_chance", java.math.BigDecimal.valueOf(tile.chance(), 2).stripTrailingZeros().toPlainString()),
                tile.dose() == 0 ? Component.translatable("menu.mekenthalpy.needs_coolant")
                        : tile.lastDose() == 0 ? Component.translatable("menu.mekenthalpy.mediator_dose", tile.dose())
                        : Component.translatable(tile.assisted() ? "menu.mekenthalpy.assisted" : "menu.mekenthalpy.last_coolant", tile.lastDose()))));
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
