package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.AutomationBlocks;
import dev.mekenthalpy.machine.AutomationTile;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class AutomationScreen extends GuiConfigurableTile<AutomationTile, MekanismTileContainer<AutomationTile>> {
    public AutomationScreen(MekanismTileContainer<AutomationTile> menu, Inventory owner, Component title) {
        super(menu, owner, title);
        dynamicSlots = true;
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(AutomationBlocks.MENU.get(), AutomationScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), SingleMachineLayout.POWER_X, SingleMachineLayout.POWER_Y));
        if (tile.variant().tank) addRenderableWidget(new FluidTankGauge(tile::tank, () -> tile.getFluidTanks(null),
              GaugeType.SMALL_MED, this, SingleMachineLayout.LEFT_X - 1, SingleMachineLayout.TANK_Y)
              .setLabel(Component.translatable(tile.variant() == AutomationBlocks.Variant.ARCANE
                    ? "fluid.mekenthalpy.experience" : "menu.mekenthalpy.fluid_in")));
        int x = tile.variant() == AutomationBlocks.Variant.FABRICATOR
              ? SingleMachineLayout.FABRICATOR_PROGRESS_X : SingleMachineLayout.PROGRESS_X;
        addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::progress,
              ProgressType.BAR, this, x, SingleMachineLayout.PROGRESS_Y));
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (!menu.getCarried().isEmpty() || !getWindows().isEmpty()
              || !(hoveredSlot instanceof InventoryContainerSlot slot) || slot.hasItem()) return;
        if (tile.isContainerReturn(slot.getInventorySlot())) {
            graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy.crafting_remainder"), mouseX, mouseY);
        } else if (slot.getSlotType() == ContainerSlotType.EXTRA) {
            String key = tile.variant() == AutomationBlocks.Variant.FABRICATOR ? "encoded_formula" : "enchant_reagent";
            graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy." + key), mouseX, mouseY);
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
