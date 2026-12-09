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

    SatchelScreen(SatchelMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 114 + 18 * menu.rows();
        inventoryLabelY = imageHeight - 94;
    }

    @Override
    protected void init() {
        super.init();
        if (!menu.filtering()) {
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

    @Override
    protected void containerTick() {
        if (menu.filtering()) {
            updateControls();
        }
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
        }
    }
}
