package dev.mekenthalpy.client;

import dev.mekenthalpy.item.portable.SatchelMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class SatchelScreen extends AbstractContainerScreen<SatchelMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private final Button[] controls = new Button[4];
    private Button previous;
    private Button next;

    SatchelScreen(SatchelMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + 18 * menu.rows();
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.filtering()) {
            if (menu.pages() > 1) {
                previous = addPageButton("<", "previous_page", 118, SatchelMenu.PREVIOUS_PAGE);
                next = addPageButton(">", "next_page", 157, SatchelMenu.NEXT_PAGE);
                updatePages();
            }
            return;
        }
        for (int i = 0; i < controls.length; i++) {
            int action = i;
            var button = Button.builder(Component.empty(), clicked -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                    .bounds(leftPos + 7 + 41 * i, topPos + 17, 39, 16).build();
            controls[i] = addRenderableWidget(button);
        }
        controls[SatchelMenu.TOGGLE_AUTO].setTooltip(Tooltip.create(label("auto_hint")));
        controls[SatchelMenu.TOGGLE_ALLOW].setTooltip(Tooltip.create(label("filter_hint")));
        controls[SatchelMenu.REMOVE_INTEGRAL].setMessage(label("remove"));
        controls[SatchelMenu.REMOVE_INTEGRAL].setTooltip(Tooltip.create(label("remove_hint")));
        updateControls();
    }

    private Button addPageButton(String text, String hint, int x, int action) {
        var button = Button.builder(Component.literal(text), clicked -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action))
                .bounds(leftPos + x, topPos + 2, 13, 13).tooltip(Tooltip.create(label(hint))).build();
        return addRenderableWidget(button);
    }

    @Override
    protected void containerTick() {
        if (menu.filtering()) {
            updateControls();
        } else if (menu.pages() > 1) {
            updatePages();
        }
    }

    private void updatePages() {
        previous.active = menu.page() > 0;
        next.active = menu.page() + 1 < menu.pages();
    }

    private void updateControls() {
        controls[SatchelMenu.TOGGLE_AUTO].setMessage(label(menu.enabled(SatchelMenu.TOGGLE_AUTO) ? "auto_on" : "auto_off"));
        controls[SatchelMenu.TOGGLE_ALLOW].setMessage(label(menu.enabled(SatchelMenu.TOGGLE_ALLOW) ? "allow" : "deny"));
        controls[SatchelMenu.TOGGLE_EXACT].setMessage(label(menu.enabled(SatchelMenu.TOGGLE_EXACT) ? "exact" : "type"));
        controls[SatchelMenu.REMOVE_INTEGRAL].visible = menu.enabled(SatchelMenu.REMOVE_INTEGRAL);
    }

    private static Component label(String key) {
        return Component.translatable("menu.mekenthalpy.satchel." + key);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int top = 18 * menu.rows() + 17;
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, top);
        graphics.blit(TEXTURE, leftPos, topPos + top, 0, 126, imageWidth, 96);
        if (menu.filtering()) {
            graphics.fill(leftPos + 7, topPos + 17, leftPos + 169, topPos + 35, 0xFFC6C6C6);
        } else {
            for (int slot = menu.visibleSlots(); slot < 9 * menu.rows(); slot++) {
                int x = leftPos + 7 + 18 * (slot % 9);
                int y = topPos + 17 + 18 * (slot / 9);
                graphics.fill(x, y, x + 18, y + 18, 0xFFC6C6C6);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (menu.pages() <= 1) {
            super.renderLabels(graphics, mouseX, mouseY);
            return;
        }
        int color = 0x404040;
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), 106), titleLabelX, titleLabelY, color, false);
        String page = (menu.page() + 1) + "/" + menu.pages();
        graphics.drawString(font, page, 144 - font.width(page) / 2, titleLabelY, color, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, color, false);
    }
}
