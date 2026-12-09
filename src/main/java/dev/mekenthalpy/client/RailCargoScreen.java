package dev.mekenthalpy.client;

import dev.mekenthalpy.item.filter.IngressFilterItem;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.mekanism.EnthalpyEnergyDisplay;
import dev.mekenthalpy.rail.RailCargoMenu;
import dev.mekenthalpy.rail.RailTransport;
import java.util.List;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.gauge.GuiEnergyGauge;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class RailCargoScreen extends GuiMekanism<RailCargoMenu> {
    public RailCargoScreen(RailCargoMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        dynamicSlots = true;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(RailTransport.CARGO_MENU.get(), RailCargoScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        if (menu.energyCart()) {
            addRenderableWidget(new GuiEnergyGauge(new GuiEnergyGauge.IEnergyInfoHandler() {
                @Override
                public long getEnergy() {
                    return EnergyUnit.FORGE_ENERGY.convertFrom(menu.storedEnergy());
                }

                @Override
                public long getMaxEnergy() {
                    return EnergyUnit.FORGE_ENERGY.convertFrom(menu.capacity());
                }
            }, GaugeType.SMALL_MED, this, 79, 16) {
                @Override
                public List<Component> getTooltipText() {
                    return List.of(EnthalpyEnergyDisplay.forgeStorage(menu.storedEnergy(), menu.capacity()));
                }
            });
        } else {
            addRenderableWidget(new FluidTankGauge(menu::displayFluid, () -> List.of(menu.displayFluid()), GaugeType.SMALL_MED, this, 79, 16));
        }
        addRenderableWidget(new RecoverPart(21, true));
        addRenderableWidget(new RecoverPart(137, false));
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }

    private final class RecoverPart extends GuiElement {
        private final boolean integral;

        private RecoverPart(int x, boolean integral) {
            super(RailCargoScreen.this, x, 32, 18, 18, Component.translatable(integral
                    ? "menu.mekenthalpy.rail.recover_integral" : "menu.mekenthalpy.rail.recover_augment"));
            this.integral = integral;
        }

        private ItemStack part() {
            return integral ? menu.integral() : menu.augment();
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (!part().isEmpty()) {
                graphics.fill(relativeX, relativeY, relativeX + width, relativeY + height, 0xFF65696E);
                graphics.fill(relativeX + 1, relativeY + 1, relativeX + width - 1, relativeY + height - 1,
                        isMouseOver(mouseX, mouseY) ? 0xFFD4DADE : 0xFFADB2B4);
            }
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            var part = part();
            if (!part.isEmpty()) {
                graphics.renderItem(part, relativeX + 1, relativeY + 1);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            var part = part();
            var text = Component.translatable("menu.mekenthalpy.rail.recover_part", part.getHoverName());
            if (!integral && part.getItem() instanceof IngressFilterItem) {
                text.append("\n").append(Component.translatable("menu.mekenthalpy.ingress.edit"));
            }
            setTooltip(part.isEmpty() ? null : Tooltip.create(text));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 1 && !integral && part().getItem() instanceof IngressFilterItem && isMouseOverCheckWindows(mouseX, mouseY)
                    && !currentlyQuickCrafting() && minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, RailCargoMenu.EDIT_FILTER);
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (!part().isEmpty() && (!integral || menu.getCarried().isEmpty())
                    && !currentlyQuickCrafting() && minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, integral ? RailCargoMenu.REMOVE_INTEGRAL : RailCargoMenu.REMOVE_AUGMENT);
            }
        }
    }
}
