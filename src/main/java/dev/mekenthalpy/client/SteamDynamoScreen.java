package dev.mekenthalpy.client;

import dev.mekenthalpy.machine.CombustionDynamoBlocks;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.element.bar.GuiHorizontalPowerBar;
import mekanism.client.gui.element.gauge.GaugeInfo;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiChemicalGauge;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.IProgressInfoHandler.IBooleanProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** A fixed steam column, charge slot and water column show the endpoints of each conversion. */
public final class SteamDynamoScreen extends CombustionDynamoScreen {
    private static final Component DIRECT_POWER = Component.translatable("menu.mekenthalpy.dynamo.direct_power");
    private static final Component BOILER_STEAM = Component.translatable("menu.mekenthalpy.dynamo.boiler_steam");
    private static final Component TURBINE_POWER = Component.translatable("menu.mekenthalpy.dynamo.turbine_power");
    private static final Component STEAM_IN = Component.translatable("menu.mekenthalpy.dynamo.steam_in");
    private static final Component STEAM_OUT = Component.translatable("menu.mekenthalpy.dynamo.steam_out");
    private static final Component WATER_IN = Component.translatable("menu.mekenthalpy.dynamo.water_in");
    private static final Component STORED_STEAM = Component.translatable("menu.mekenthalpy.dynamo.stored_steam");
    private static final Component STORED_WATER = Component.translatable("menu.mekenthalpy.dynamo.stored_water");
    private static final int STEAM_X = 25, WATER_X = 133, GAUGE_Y = 18;
    private static final int POWER_BAR_X = 115;
    private static final int CHARGE_FLOW_Y = SingleMachineLayout.STEAM_CHARGE_Y + 4;

    private GuiChemicalGauge steam;
    private FluidTankGauge water;
    private GuiProgress boilerArrow, turbineArrow, fuelArrow, fuelFlame;

    SteamDynamoScreen(MekanismTileContainer<CombustionDynamoTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void addProcessWidgets() {
        steam = addRenderableWidget(new GuiChemicalGauge(tile::steam, () -> tile.getChemicalTanks(null),
                GaugeType.SMALL_MED, this, STEAM_X, GAUGE_Y) {
            @Override
            protected GaugeInfo getGaugeColor() {
                return switch (tile.steamService()) {
                    case CombustionDynamoTile.BOILER -> GaugeInfo.BLUE;
                    case CombustionDynamoTile.TURBINE -> GaugeInfo.RED;
                    default -> GaugeInfo.STANDARD;
                };
            }
        });
        water = addRenderableWidget(new FluidTankGauge(tile::water, () -> tile.getFluidTanks(null),
                GaugeType.SMALL_MED, this, WATER_X, GAUGE_Y) {
            @Override
            protected GaugeInfo getGaugeColor() {
                return usesWater(tile.steamService()) ? GaugeInfo.RED : GaugeInfo.STANDARD;
            }
        });
        boilerArrow = addRenderableWidget(new GuiProgress((IBooleanProgressInfoHandler) tile::getActive,
                ProgressType.LARGE_LEFT, this, 64, 31));
        IBooleanProgressInfoHandler generating = () -> tile.generatedLastTick() > 0;
        turbineArrow = addRenderableWidget(new GuiProgress(generating, ProgressType.SMALL_RIGHT, this, 47, CHARGE_FLOW_Y));
        fuelArrow = addRenderableWidget(new GuiProgress(generating, ProgressType.SMALL_LEFT, this, 101, CHARGE_FLOW_Y));
        int fuelY = tile.variant() == CombustionDynamoBlocks.Variant.FOOD ? SingleMachineLayout.PAIR_TOP_Y : SingleMachineLayout.MIDDLE_Y;
        fuelFlame = addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::flameLevel, ProgressType.FLAME, this,
                SingleMachineLayout.STEAM_FUEL_X + 1, fuelY - ProgressType.FLAME.getHeight() - 3));
        addRenderableWidget(new GuiHorizontalPowerBar(this, tile.energy(), POWER_BAR_X, 75));
        updateFlow();
    }

    private static boolean usesWater(int mode) {
        return mode == CombustionDynamoTile.WATER_POWER || mode == CombustionDynamoTile.BOILER;
    }

    private void updateFlow() {
        int mode = tile.steamService();
        boilerArrow.visible = mode == CombustionDynamoTile.BOILER;
        turbineArrow.visible = mode == CombustionDynamoTile.TURBINE;
        fuelFlame.visible = !turbineArrow.visible;
        fuelArrow.visible = !boilerArrow.visible && !turbineArrow.visible;
        steam.visible = mode != CombustionDynamoTile.FUEL_POWER || !tile.steam().isEmpty();
        water.visible = mode != CombustionDynamoTile.FUEL_POWER || !tile.water().isEmpty();
        steam.setLabel(boilerArrow.visible ? STEAM_OUT : turbineArrow.visible ? STEAM_IN : STORED_STEAM);
        water.setLabel(usesWater(mode) ? WATER_IN : STORED_WATER);
    }

    @Override
    public void containerTick() {
        super.containerTick();
        updateFlow();
    }

    @Override
    protected void renderInventoryText(GuiGraphics graphics) {
        renderInventoryText(graphics, POWER_BAR_X - 2);
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        super.drawForegroundText(graphics, mouseX, mouseY);
        Component mode = boilerArrow.visible ? BOILER_STEAM : turbineArrow.visible ? TURBINE_POWER : DIRECT_POWER;
        drawScrollingString(graphics, mode, 48, 62, TextAlignment.CENTER, titleTextColor(), 80, 0, false);
        if (steam.visible) drawScrollingString(graphics, steam.getLabel(), STEAM_X + steam.getWidth() + 2, GAUGE_Y + 1,
                TextAlignment.LEFT, titleTextColor(), 46, 0, false);
        if (water.visible) drawScrollingString(graphics, water.getLabel(), 92, GAUGE_Y + 1,
                TextAlignment.RIGHT, titleTextColor(), WATER_X - 92 - 1, 0, false);
    }
}
