package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import dev.mekenthalpy.menu.BufferMenu;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class BufferScreen extends GuiConfigurableTile<BufferTile, MekanismTileContainer<BufferTile>> {
    private static final int STOCK_CONTROL_Y = 58;
    private final int[] selectedSlots = new int[2];

    public BufferScreen(MekanismTileContainer<BufferTile> menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        dynamicSlots = true;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(BufferBlocks.MENU.get(), BufferScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        if (tile.variant() == BufferBlocks.Variant.FLUIDS) {
            addRenderableWidget(new FluidTankGauge(() -> tile.tank(0), () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 50, 18));
            addRenderableWidget(new FluidTankGauge(() -> tile.tank(1), () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 108, 18));
        } else {
            for (int bay = 0; bay < 2; bay++) {
                int x = stockX(bay);
                int sideX = bay == 0 ? 24 : 140;
                addRenderableWidget(new RuleGrid(bay, sideX));
                addRenderableWidget(new MatchControl(bay, sideX));
                addRenderableWidget(new StockControl(bay, 0, x));
                addRenderableWidget(new StockControl(bay, -1, x + 17));
                addRenderableWidget(new StockControl(bay, 1, x + 48));
                addRenderableWidget(new BatchControl(bay, x + 60));
            }
        }
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        if (tile.variant() == BufferBlocks.Variant.ITEMS) {
            for (int bay = 0; bay < 2; bay++) {
                int selected = selectedSlot(bay);
                if (selected >= 0) {
                    int x = 42 + bay * 56 + selected % 2 * 18;
                    int y = 22 + selected / 2 * 18;
                    graphics.renderOutline(x - 1, y - 1, 18, 18, 0xFF4A9F9B);
                }
                if (!tile.stockFilter(bay, selected).isEmpty()) {
                    String count = Integer.toString(tile.stockTarget(bay, selected));
                    graphics.drawString(font, count, stockX(bay) + 37 - font.width(count) / 2, STOCK_CONTROL_Y + 3, titleTextColor(), false);
                }
            }
        }
        super.drawForegroundText(graphics, mouseX, mouseY);
    }

    private static int stockX(int bay) {
        return 25 + bay * 70;
    }

    private int selectedSlot(int bay) {
        return tile.stockPerSlot(bay) ? selectedSlots[bay] : -1;
    }

    private void sendButton(int button) {
        if (!currentlyQuickCrafting() && minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
        }
    }

    private void renderRuleButton(GuiGraphics graphics, GuiElement element, int x, int y, int mouseX, int mouseY) {
        graphics.fill(x, y, x + 14, y + 14, 0xFF71777A);
        graphics.fill(x + 1, y + 1, x + 13, y + 13,
                element.isMouseOver(mouseX, mouseY) ? 0xFFD7DCDD : 0xFFADB2B4);
    }

    private final class RuleGrid extends GuiElement {
        private final int bay;

        private RuleGrid(int bay, int x) {
            super(BufferScreen.this, x, 22, 14, 14, Component.translatable("menu.mekenthalpy.buffer.shared_rule"));
            this.bay = bay;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderRuleButton(graphics, this, relativeX, relativeY, mouseX, mouseY);
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            if (!tile.stockPerSlot(bay)) {
                graphics.fill(relativeX + 2, relativeY + 6, relativeX + 12, relativeY + 8, 0xFF63696D);
                return;
            }
            for (int slot = 0; slot < 4; slot++) {
                int x = relativeX + 2 + (slot % 2) * 5;
                int y = relativeY + 2 + (slot / 2) * 5;
                int color = slot == selectedSlots[bay] ? 0xFF328A85 : 0xFF63696D;
                graphics.fill(x, y, x + 4, y + 4, color);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            setTooltip(Tooltip.create(Component.translatable(tile.stockPerSlot(bay)
                    ? "menu.mekenthalpy.buffer.slot_rules" : "menu.mekenthalpy.buffer.shared_rule")));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == 1 && isMouseOverCheckWindows(mouseX, mouseY) && tile.stockPerSlot(bay)) {
                sendButton(BufferMenu.slotModeButton(bay));
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (tile.stockPerSlot(bay)) {
                int column = mouseX - getX() >= 7 ? 1 : 0;
                int row = mouseY - getY() >= 7 ? 2 : 0;
                selectedSlots[bay] = column + row;
            } else {
                sendButton(BufferMenu.slotModeButton(bay));
            }
        }
    }

    private final class MatchControl extends GuiElement {
        private final int bay;

        private MatchControl(int bay, int x) {
            super(BufferScreen.this, x, 40, 14, 14, Component.translatable("menu.mekenthalpy.buffer.exact_match"));
            this.bay = bay;
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (tile.stockPerSlot(bay)) {
                renderRuleButton(graphics, this, relativeX, relativeY, mouseX, mouseY);
            }
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            if (tile.stockPerSlot(bay)) {
                String icon = tile.stockItemOnly(bay) ? "~" : "=";
                graphics.drawString(font, icon, relativeX + (width - font.width(icon)) / 2, relativeY + 3, titleTextColor(), false);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            if (tile.stockPerSlot(bay)) {
                setTooltip(Tooltip.create(Component.translatable(tile.stockItemOnly(bay)
                        ? "menu.mekenthalpy.buffer.item_match" : "menu.mekenthalpy.buffer.exact_match")));
            } else {
                clearTooltip();
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (tile.stockPerSlot(bay)) {
                sendButton(BufferMenu.matchButton(bay));
            }
        }
    }

    private final class StockControl extends GuiElement {
        private final int bay;
        private final int delta;

        private StockControl(int bay, int delta, int x) {
            super(BufferScreen.this, x, STOCK_CONTROL_Y, delta == 0 ? 14 : 11, 13,
                    Component.translatable(delta == 0 ? "menu.mekenthalpy.buffer.sample" : "menu.mekenthalpy.buffer.target"));
            this.bay = bay;
            this.delta = delta;
        }

        private boolean enabled() {
            return delta == 0 || !tile.stockFilter(bay, selectedSlot(bay)).isEmpty();
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (enabled()) {
                graphics.fill(relativeX, relativeY, relativeX + width, relativeY + height, 0xFF71777A);
                graphics.fill(relativeX + 1, relativeY + 1, relativeX + width - 1, relativeY + height - 1,
                        isMouseOver(mouseX, mouseY) ? 0xFFC5CED0 : 0xFFADB2B4);
            }
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            if (!enabled()) {
                return;
            }
            var sample = tile.stockFilter(bay, selectedSlot(bay));
            if (delta == 0 && !sample.isEmpty()) {
                graphics.pose().pushPose();
                graphics.pose().translate(relativeX + 1, relativeY + 1, 0);
                graphics.pose().scale(0.68F, 0.68F, 1);
                graphics.renderItem(sample, 0, 0);
                graphics.pose().popPose();
            } else {
                String glyph = delta < 0 ? "-" : "+";
                graphics.drawString(font, glyph, relativeX + (width - font.width(glyph)) / 2, relativeY + 3, titleTextColor(), false);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            if (!enabled()) {
                clearTooltip();
            } else if (delta == 0) {
                setTooltip(Tooltip.create(Component.translatable("menu.mekenthalpy.buffer.sample")));
            } else {
                int selected = selectedSlot(bay);
                setTooltip(Tooltip.create(Component.translatable("menu.mekenthalpy.buffer.target",
                        tile.stockCount(bay, selected), tile.stockTarget(bay, selected))));
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (enabled()) {
                int selected = selectedSlot(bay);
                int button = delta == 0 ? BufferMenu.sampleButton(bay, selected)
                        : BufferMenu.targetButton(bay, selected, delta > 0, Screen.hasShiftDown());
                sendButton(button);
            }
        }
    }

    private final class BatchControl extends GuiElement {
        private final int bay;

        private BatchControl(int bay, int x) {
            super(BufferScreen.this, x, STOCK_CONTROL_Y, 10, 13, Component.translatable("menu.mekenthalpy.buffer.mode_batch"));
            this.bay = bay;
        }

        private boolean enabled() {
            return tile.stockConfigured(bay);
        }

        @Override
        public void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            if (enabled()) {
                graphics.fill(relativeX, relativeY, relativeX + width, relativeY + height, 0xFF71777A);
                graphics.fill(relativeX + 1, relativeY + 1, relativeX + width - 1, relativeY + height - 1,
                        isMouseOver(mouseX, mouseY) ? 0xFFD7DCDD : 0xFFADB2B4);
            }
        }

        @Override
        public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
            if (enabled()) {
                int color = !tile.stockBatchMode(bay) ? 0xFF63696D : tile.stockReleasing(bay) ? 0xFF3D8063 : 0xFF996A27;
                graphics.fill(relativeX + 2, relativeY + 3, relativeX + 8, relativeY + 5, color);
                graphics.fill(relativeX + 2, relativeY + 8, relativeX + 8, relativeY + 10, color);
            }
        }

        @Override
        public void updateTooltip(int mouseX, int mouseY) {
            if (!enabled()) {
                clearTooltip();
            } else if (!tile.stockBatchMode(bay)) {
                setTooltip(Tooltip.create(Component.translatable("menu.mekenthalpy.buffer.mode_continuous")));
            } else {
                setTooltip(Tooltip.create(Component.translatable(tile.stockReleasing(bay)
                        ? "menu.mekenthalpy.buffer.mode_releasing" : "menu.mekenthalpy.buffer.mode_filling")));
            }
        }

        @Override
        public void onClick(double mouseX, double mouseY) {
            if (enabled()) {
                sendButton(BufferMenu.batchButton(bay));
            }
        }
    }
}
