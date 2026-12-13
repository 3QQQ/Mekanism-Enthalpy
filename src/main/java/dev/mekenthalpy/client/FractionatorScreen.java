package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.fluid.EnthalpyFluids;
import dev.mekenthalpy.machine.FactoryGridLayout;
import dev.mekenthalpy.machine.FractionatorBlocks;
import dev.mekenthalpy.machine.FractionatorTile;
import mekanism.client.ClientRegistrationUtil;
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
    private static final int TANK_X = 17;
    private static final int TANK_STEP = 36;
    private static final int GROUP_WIDTH = 2 * TANK_STEP + 18;
    private static final String[] PORT_LABELS = {"fractionator_feed", "fractionator_light_short", "fractionator_heavy_short"};

    public FractionatorScreen(MekanismTileContainer<FractionatorTile> menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, menu.getTileEntity().lineCount(), FactoryGridLayout.FLUID_ONLY);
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
            addFactoryFluidTank(0, tile.fluidPort(0), Component.translatable("menu.mekenthalpy.fractionator_feed"));
            addFactoryFluidTank(1, tile.fluidPort(1), Component.translatable("menu.mekenthalpy.fractionator_light_short"));
            addFactoryFluidTank(2, tile.fluidPort(2), Component.translatable("menu.mekenthalpy.fractionator_heavy_short"));
        } else {
            addSinglePower(tile.energy());
            for (int port = 0; port < 3; port++) {
                int tank = port;
                addRenderableWidget(new FluidTankGauge(() -> tile.tank(0, tank), () -> tile.getFluidTanks(null),
                        GaugeType.SMALL, this, TANK_X + TANK_STEP * port, 29));
            }
        }
    }

    @Override
    protected double laneProgress(int line) {
        return tile.scaledProgress(line);
    }

    @Override
    protected void drawSingleMachine(GuiGraphics graphics) {
        for (int port = 0; port < PORT_LABELS.length; port++) {
            var label = Component.translatable("menu.mekenthalpy." + PORT_LABELS[port]);
            int center = TANK_X + TANK_STEP * port + 9;
            graphics.drawString(font, label, center - font.width(label) / 2, 17, titleTextColor(), false);
        }
        graphics.fill(TANK_X, 63, TANK_X + GROUP_WIDTH, 65, 0xFF394148);
        graphics.fill(TANK_X, 63, TANK_X + (int) (GROUP_WIDTH * tile.scaledProgress(0)), 65, 0xFF53B4C3);
    }
}
