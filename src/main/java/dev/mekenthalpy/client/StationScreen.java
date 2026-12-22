package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.transit.StationMenu;
import java.util.List;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiInnerScreen;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class StationScreen extends GuiMekanism<StationMenu> {
    private int selected;
    private MekanismButton action;

    public StationScreen(StationMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = panelHeight();
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(StationMenu.TYPE.get(), StationScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        boolean paged = menu.quotes().size() > 1;
        int left = paged ? 29 : 8;
        var screen = new GuiInnerScreen(this, left, 19, imageWidth - 2 * left, 51, this::destination);
        screen.tooltip(() -> clippedLabel() ? List.of(Component.literal(menu.quotes().get(selected).label())) : List.of());
        addRenderableWidget(screen);
        if (paged) {
            addRenderableWidget(new MekanismButton(this, 8, 35, 18, 18, Component.literal("<"),
                  (button, x, y) -> select(-1), null));
            addRenderableWidget(new MekanismButton(this, imageWidth - 26, 35, 18, 18, Component.literal(">"),
                  (button, x, y) -> select(1), null));
        }
        action = null;
        if (menu.quotes().isEmpty() && !menu.canCancel()) return;
        action = addRenderableWidget(new MekanismButton(this, (imageWidth - 92) / 2, paged ? 91 : 79, 92, 18,
              text("board"), (button, x, y) -> send(menu.canCancel() ? StationMenu.CANCEL : selected), null));
        updateAction();
    }

    private int labelWidth() { return imageWidth - (menu.quotes().size() > 1 ? 70 : 28); }

    private boolean clippedLabel() {
        return !menu.quotes().isEmpty() && font.width(menu.quotes().get(selected).label()) > labelWidth();
    }

    private int panelHeight() {
        if (menu.quotes().isEmpty() && !menu.canCancel()) return 78;
        return menu.quotes().size() > 1 ? 120 : 108;
    }

    private void updateAction() {
        if (action == null) return;
        action.setMessage(text(menu.canCancel() ? "cancel_trip" : "board"));
        action.visible = menu.canCancel() || !menu.quotes().isEmpty();
        action.active = menu.canCancel() || !menu.busy() && !menu.quotes().isEmpty();
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (imageHeight != panelHeight()) {
            imageHeight = panelHeight();
            resize(minecraft, width, height);
        }
        updateAction();
    }

    private List<Component> destination() {
        if (menu.quotes().isEmpty()) return List.of(text("no_route_short"));
        var quote = menu.quotes().get(selected);
        String label = clippedLabel() ? font.plainSubstrByWidth(quote.label(), labelWidth() - font.width("…")) + "…" : quote.label();
        return List.of(Component.literal(label),
              text("arrival_time", quote.ticks()),
              text("fare", EnergyDisplay.of(quote.fare()).getTextComponent()));
    }

    private boolean select(int delta) {
        if (!menu.quotes().isEmpty()) selected = Math.floorMod(selected + delta, menu.quotes().size());
        return true;
    }

    private boolean send(int action) {
        if (minecraft != null && minecraft.gameMode != null && (action == StationMenu.CANCEL || !menu.quotes().isEmpty())) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
        }
        return true;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("transit.mekenthalpy." + key, args);
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        if (menu.quotes().size() > 1) {
            var index = Component.literal((selected + 1) + "/" + menu.quotes().size());
            graphics.drawString(font, index, (imageWidth - font.width(index)) / 2, 77, titleTextColor(), false);
        }
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
