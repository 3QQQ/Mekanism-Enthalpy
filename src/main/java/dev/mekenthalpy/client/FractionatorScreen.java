package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import mekanism.client.ClientRegistrationUtil;
import mekanism.client.gui.element.bar.GuiHorizontalPowerBar;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class FractionatorScreen extends FactoryProcessingScreen<FractionatorTile> {
    public FractionatorScreen(MekanismTileContainer<FractionatorTile> menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.FLUID_ONLY);
        if (!factory) {
            imageHeight = 222;
            titleLabelY = 4;
            inventoryLabelY += 56;
        }
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(FractionatorBlocks.MENU.get(), FractionatorScreen::new);
        event.register(FractionatorBlocks.FACTORY_MENU.get(), FractionatorScreen::new);
    }

    @SubscribeEvent
    public static void registerFluid(RegisterClientExtensionsEvent event) {
        ClientRegistrationUtil.registerFluidExtensions(event, EnthalpyFluids.registry());
    }

    @SubscribeEvent
    public static void registerFluidLayers(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (var fluid : EnthalpyFluids.entries()) {
                ItemBlockRenderTypes.setRenderLayer(fluid.get(), RenderType.translucent());
                ItemBlockRenderTypes.setRenderLayer(fluid.getFlowingFluid().get(), RenderType.translucent());
            }
        });
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        if (factory) {
            addFactoryPower(tile.energy());
            addFluidPort(Component.translatable("menu.mekenthalpy.fractionator_feed"), 3, line -> tile.tank(line, 0));
            addFluidPort(Component.translatable("menu.mekenthalpy.fractionator_light_short"), 3, line -> tile.tank(line, 1));
            addFluidPort(Component.translatable("menu.mekenthalpy.fractionator_heavy_short"), 3, line -> tile.tank(line, 2));
        } else {
            addRenderableWidget(new GuiHorizontalPowerBar(this, tile.energy(), 8, 121));
            for (int port = 0; port < 3; port++) {
                int tank = port;
                addRenderableWidget(new FluidTankGauge(() -> tile.tank(0, tank), () -> tile.getFluidTanks(null),
                        GaugeType.SMALL, this, 8 + 20 * port, 24));
            }
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected void drawSingleMachine(GuiGraphics graphics) {
        graphics.drawString(font, Component.translatable("menu.mekenthalpy.fractionator_ports"), 8, 13, titleTextColor(), false);
        graphics.fill(8, 57, 66, 59, 0xFF394148);
        graphics.fill(8, 57, 8 + (int) (58 * tile.scaledProgress(0)), 59, 0xFF53B4C3);
    }
}
