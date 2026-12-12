package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.ArrayList;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Allows retrieval from a saved factory when CoFH Core has been removed. */
@Mod.EventBusSubscriber(modid = Enthalpy.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RedstoneFactoryScreen extends AbstractContainerScreen<RedstoneFactoryMenu> {
    private Button experience;

    public RedstoneFactoryScreen(RedstoneFactoryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = menu.panelWidth();
        imageHeight = menu.panelHeight();
        inventoryLabelX = menu.inventoryX();
        inventoryLabelY = menu.inventoryLabelY();
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (ModList.get().isLoaded("cofh_core")) {
                ThermalFactoryScreen.register();
            } else {
                MenuScreens.register(RedstoneFactoryMenu.TYPE.get(), RedstoneFactoryScreen::new);
            }
        });
    }

    @Override
    protected void init() {
        super.init();
        experience = addRenderableWidget(Button.builder(Component.literal("XP"), button ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                .bounds(leftPos + menu.railX() - 1, topPos + menu.xpY(), 18, 14).build());
        updateExperienceButton();
    }

    private void updateExperienceButton() {
        experience.setY(topPos + menu.xpY());
        experience.visible = menu.xp() > 0;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        updateExperienceButton();
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        drawFrame(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (var slot : menu.slots) {
            if (slot.isActive()) {
                int x = leftPos + slot.x - 1;
                int y = topPos + slot.y - 1;
                graphics.fill(x, y, x + 18, y + 18, 0xFFF4F4F4);
                graphics.fill(x, y, x + 17, y + 17, 0xFF545454);
                graphics.fill(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
            }
        }
    }

    static void drawFrame(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x + 1, y, x + width - 1, y + height, 0xFF343434);
        graphics.fill(x, y + 1, x + width, y + height - 1, 0xFF343434);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFF777777);
        graphics.fill(x + 1, y + 1, x + width - 3, y + height - 3, 0xFFF7F7F7);
        graphics.fill(x + 3, y + 3, x + width - 3, y + height - 3, 0xFFC6C6C6);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        drawFactoryTitle(graphics, font, title, imageWidth);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        drawCatalystCount(graphics, font, menu);
    }

    static void drawCatalystCount(GuiGraphics graphics, Font font, RedstoneFactoryMenu menu) {
        var catalyst = menu.catalystSlot();
        if (catalyst != null && catalyst.hasItem()) {
            var pose = graphics.pose();
            pose.pushPose();
            pose.translate(0, 0, 100);
            graphics.renderItemDecorations(font, catalyst.getItem(), catalyst.x, catalyst.y, Integer.toString(menu.catalystCount()));
            pose.popPose();
        }
    }

    static void drawCatalystTooltip(GuiGraphics graphics, Font font, RedstoneFactoryMenu menu, int mouseX, int mouseY) {
        var slot = menu.catalystSlot();
        if (ThermalEndpoints.isSlotSeal(slot.getItem())) {
            graphics.renderTooltip(font, slot.getItem(), mouseX, mouseY);
            return;
        }
        var lines = new ArrayList<Component>();
        if (slot.hasItem()) {
            lines.add(slot.getItem().getHoverName());
        }
        String sharedLabel = switch (menu.variant().process()) {
            case CHILLING -> "menu.mekenthalpy.factory_shared_mold";
            case PRESSING -> "menu.mekenthalpy.factory_shared_die";
            case INSOLATING -> "menu.mekenthalpy.factory_shared_nutrient";
            default -> "menu.mekenthalpy.factory_shared_catalyst";
        };
        lines.add(Component.translatable(sharedLabel, menu.catalystCount(), menu.lines(),
                slot.hasItem() ? slot.getItem().getMaxStackSize() : 64));
        if (menu.catalystAvailable() < menu.catalystCount()) {
            lines.add(Component.translatable("menu.mekenthalpy.factory_reserved_catalyst", menu.catalystCount() - menu.catalystAvailable()));
        }
        graphics.renderTooltip(font, lines, Optional.empty(), mouseX, mouseY);
    }

    @Override
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        if (hoveredSlot == menu.chargeSlot() && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            graphics.renderTooltip(font, Component.translatable("menu.mekenthalpy.factory_charge_slot"), mouseX, mouseY);
        } else if (hoveredSlot != null && hoveredSlot == menu.catalystSlot() && menu.getCarried().isEmpty()) {
            drawCatalystTooltip(graphics, font, menu, mouseX, mouseY);
        } else {
            super.renderTooltip(graphics, mouseX, mouseY);
        }
    }

    static void drawFactoryTitle(GuiGraphics graphics, Font font, Component title, int width) {
        int textWidth = font.width(title);
        float scale = Math.min(1, (width - 52) / (float) Math.max(1, textWidth));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((width - textWidth * scale) / 2, 6, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, title, 0, 0, 0x404040, false);
        pose.popPose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        updateExperienceButton();
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
