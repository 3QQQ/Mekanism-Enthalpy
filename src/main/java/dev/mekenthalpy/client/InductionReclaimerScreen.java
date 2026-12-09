package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.InductionReclaimerBlocks;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import java.math.BigDecimal;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.IProgressInfoHandler;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class InductionReclaimerScreen
        extends FactoryProcessingScreen<InductionReclaimerTile> {
    public InductionReclaimerScreen(MekanismTileContainer<InductionReclaimerTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.getTileEntity().lineCount(), menu.getTileEntity().factoryLayout());
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(InductionReclaimerBlocks.MENU.get(), InductionReclaimerScreen::new);
        event.register(InductionReclaimerBlocks.FACTORY_MENU.get(), InductionReclaimerScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
        } else {
            addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
            addRenderableWidget(new GuiProgress((IProgressInfoHandler) tile::scaledProgress, ProgressType.BAR, this, 73, 37) {
                @Override
                public void updateTooltip(int mouseX, int mouseY) {
                    if (tile.byproductChance() > 0) {
                        setTooltip(Tooltip.create(laneStatus(0)));
                    } else {
                        super.updateTooltip(mouseX, mouseY);
                    }
                }
            });
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected boolean showLaneNumbers() {
        return false;
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty() && getWindows().isEmpty()
                && hoveredSlot instanceof InventoryContainerSlot slot && !slot.hasItem()) {
            var inventorySlot = slot.getInventorySlot();
            if (tile.isAdditiveSlot(inventorySlot)) {
                graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy.additive_input"), mouseX, mouseY);
            } else if (tile.isSharedTailingsSlot(inventorySlot)) {
                graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy.shared_tailings"), mouseX, mouseY);
            }
        }
    }

    @Override
    protected Component laneStatus(int line) {
        int chance = tile.byproductChance(line);
        return chance > 0 ? Component.translatable("menu.mekenthalpy.reclaimer_chance", percentage(chance)) : Component.empty();
    }

    private static String percentage(int chance) {
        return BigDecimal.valueOf(chance, 2).stripTrailingZeros().toPlainString();
    }

}
