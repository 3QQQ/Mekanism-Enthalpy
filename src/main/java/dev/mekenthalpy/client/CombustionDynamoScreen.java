package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.client.gui.element.tab.GuiHeatTab;
import mekanism.common.util.text.EnergyDisplay;
import mekanism.common.MekanismLang;
import mekanism.common.util.MekanismUtils;
import mekanism.common.util.UnitDisplayUtils.TemperatureUnit;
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
public class CombustionDynamoScreen extends GuiConfigurableTile<CombustionDynamoTile, MekanismTileContainer<CombustionDynamoTile>> {
    public CombustionDynamoScreen(MekanismTileContainer<CombustionDynamoTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        dynamicSlots = true;
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(CombustionDynamoBlocks.MENU.get(), CombustionDynamoScreen::create);
    }

    private static CombustionDynamoScreen create(MekanismTileContainer<CombustionDynamoTile> menu, Inventory inventory, Component title) {
        return menu.getTileEntity().variant().supportsSteam() ? new SteamDynamoScreen(menu, inventory, title)
                : new CombustionDynamoScreen(menu, inventory, title);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, () -> java.util.List.of(
              MekanismLang.STORING.translate(EnergyDisplay.of(tile.energy())),
              Component.translatable("menu.mekenthalpy.generator_production",
                    EnergyDisplay.of(tile.generatedLastTick()).getTextComponent()))));
        if (tile.isReactant()) addRenderableWidget(new GuiHeatTab(this, () -> java.util.List.of(
                MekanismLang.TEMPERATURE.translate(MekanismUtils.getTemperatureDisplay(tile.temperature(), TemperatureUnit.KELVIN, true)),
                Component.translatable("menu.mekenthalpy.heat_share", java.math.BigDecimal.valueOf(tile.heatShare(), 2).stripTrailingZeros().toPlainString()))));
        addProcessWidgets();
    }

    protected void addProcessWidgets() {
        addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), SingleMachineLayout.POWER_X, SingleMachineLayout.POWER_Y));
        addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::flameLevel, ProgressType.FLAME, this,
                SingleMachineLayout.CENTER_X + 1, SingleMachineLayout.MIDDLE_Y + 1));
        if (tile.usesFluid()) {
            addRenderableWidget(new FluidTankGauge(tile::fuelTank, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this,
                    SingleMachineLayout.LEFT_X - 1, SingleMachineLayout.TANK_Y)
                    .setLabel(Component.translatable(tile.isReactant() ? "menu.mekenthalpy.reaction_fuel" : "menu.mekenthalpy.liquid_fuel")));
            if (tile.coolant() != null) {
                addRenderableWidget(new FluidTankGauge(tile::coolant, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this,
                        SingleMachineLayout.INPUT_X - 1, SingleMachineLayout.TANK_Y).setLabel(Component.translatable("menu.mekenthalpy.element_coolant")));
            }
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
