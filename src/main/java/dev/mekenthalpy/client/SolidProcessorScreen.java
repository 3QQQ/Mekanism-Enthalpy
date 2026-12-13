package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.SingleMachineLayout;
import dev.mekenthalpy.machine.SolidProcessorBlocks;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.recipe.SolidProcessingRecipe.Kind;
import mekanism.api.inventory.IInventorySlot;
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
public final class SolidProcessorScreen extends FactoryProcessingScreen<SolidProcessorTile> {
    public SolidProcessorScreen(MekanismTileContainer<SolidProcessorTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), menu.getTileEntity().variant().layout());
        if (!factory && tile.variant().kind() == Kind.BREWING) {
            imageHeight += SolidProcessorBlocks.BREWER_INVENTORY_OFFSET;
            inventoryLabelY += SolidProcessorBlocks.BREWER_INVENTORY_OFFSET;
        }
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(SolidProcessorBlocks.MENU.get(), SolidProcessorScreen::new);
        event.register(SolidProcessorBlocks.FACTORY_MENU.get(), SolidProcessorScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        var kind = tile.variant().kind();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
            if (kind == Kind.BREWING) {
                addFactoryFluidTank(0, tile.liquid(), Component.translatable("menu.mekenthalpy.fluid_in"));
                addFactoryFluidTank(1, tile.brewedLiquid(), Component.translatable("menu.mekenthalpy.fluid_out"));
            } else if (kind.hasTank()) {
                addFactoryFluidTank(0, tile.liquid(), Component.translatable(kind.hasFluidInput()
                        ? "menu.mekenthalpy.fluid_in" : "menu.mekenthalpy.fluid_out"));
            }
        } else {
            addSinglePower(tile.energy());
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) () -> tile.scaledProgress(0),
                    ProgressType.BAR, this, SingleMachineLayout.PROGRESS_X, SingleMachineLayout.PROGRESS_Y));
            if (kind == Kind.BREWING) {
                addSingleFluidGauge(tile::liquid, SingleMachineLayout.LEFT_X);
                addSingleFluidGauge(tile::brewedLiquid, SingleMachineLayout.RIGHT_X);
            } else if (kind.hasTank()) {
                addSingleFluidGauge(tile::liquid, kind.hasFluidInput() ? SingleMachineLayout.LEFT_X : SingleMachineLayout.RIGHT_X);
            }
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected Component emptySlotTooltip(IInventorySlot slot) {
        return tile.isExtraOutputSlot(slot) ? Component.translatable("menu.mekenthalpy.byproduct_output") : null;
    }
}
