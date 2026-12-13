package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.RockMelterBlocks;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.menu.RockMelterMenu;
import dev.mekenthalpy.machine.SingleMachineLayout;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.progress.GuiProgress;
import mekanism.client.gui.element.progress.ProgressType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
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
            addFactoryFluidTank(0, tile.outputPort(), Component.translatable("menu.mekenthalpy.fluid_out"));
        } else {
            addSinglePower(tile.energy());
            addSingleFluidGauge(() -> tile.outputTank(0), SingleMachineLayout.OUTPUT_X);
            addRenderableWidget(new GuiProgress(() -> tile.scaledProgress(0), ProgressType.BAR, this,
                    SingleMachineLayout.PROGRESS_X, SingleMachineLayout.PROGRESS_Y));
        }
        int sourceX = factory ? FactoryGridLayout.FLUID_OUTPUT.sourceButtonX(tile.lineCount()) : SingleMachineLayout.RIGHT_X;
        var source = new MekanismButton(this, sourceX, factory ? FactoryGridLayout.FLUID_BUCKET_Y + 1 : SingleMachineLayout.MIDDLE_Y + 1,
                16, 14, Component.literal("↔"), (button, mouseX, mouseY) -> {
                    if (minecraft == null || minecraft.gameMode == null || currentlyQuickCrafting()) {
                        return false;
                    }
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RockMelterMenu.TOGGLE_SOURCE);
                    return true;
                }) {
            @Override
            public void tick() {
                super.tick();
                visible = tile.canChooseMeltingSource();
            }

            @Override
            public void updateTooltip(int mouseX, int mouseY) {
                var provider = Component.translatable(tile.prefersMetalworks()
                        ? "menu.mekenthalpy.melting_source_metalworks" : "menu.mekenthalpy.melting_source_forgebound");
                setTooltip(Tooltip.create(Component.translatable("menu.mekenthalpy.melting_source", provider)
                        .append("\n").append(Component.translatable("menu.mekenthalpy.melting_source_switch"))));
            }
        };
        source.visible = tile.canChooseMeltingSource();
        addRenderableWidget(source);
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
            var label = laneStatus(0);
            graphics.drawString(font, label, 74 - font.width(label) / 2, 57, 0x85421C, false);
        }
    }
}
