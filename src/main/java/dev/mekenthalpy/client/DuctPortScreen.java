package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.duct.DuctPortMenu;
import dev.mekenthalpy.duct.DuctTile;
import dev.mekenthalpy.duct.Ducts;
import java.util.ArrayList;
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
public final class DuctPortScreen extends GuiMekanism<DuctPortMenu> {
    public DuctPortScreen(DuctPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = menu.kind() != 0 || !menu.filter().isEmpty() ? 108 : 82;
        titleLabelY = 4;
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(DuctPortMenu.TYPE.get(), DuctPortScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        var panel = new GuiInnerScreen(this, 8, 19, imageWidth - 16, 55, this::status);
        panel.tooltip(() -> font.width(partName()) > imageWidth - 26 ? List.of(partName()) : List.of());
        addRenderableWidget(panel);
        boolean setting = menu.kind() != 0, filter = !menu.filter().isEmpty();
        int width = setting && filter ? 78 : 96;
        int left = (imageWidth - width) / 2;
        if (setting) addRenderableWidget(new MekanismButton(this, filter ? 8 : left, 81, width, 18,
              text("cycle"), (button, x, y) -> send(0), null));
        if (filter) addRenderableWidget(new MekanismButton(this, setting ? imageWidth - 8 - width : left, 81, width, 18,
              text("filter"), (button, x, y) -> send(1), null));
    }

    private Component partName() {
        return (menu.module().isEmpty() ? menu.filter() : menu.module()).getHoverName();
    }

    private List<Component> status() {
        var lines = new ArrayList<Component>();
        var name = partName();
        lines.add(font.width(name) <= imageWidth - 26 ? name : Component.literal(
              font.plainSubstrByWidth(name.getString(), imageWidth - 26 - font.width("…")) + "…"));
        lines.add(text("rate", amount(menu.rate())));
        if (menu.kind() == 2) {
            lines.add(menu.step() == 0 ? Component.translatable("message.mekenthalpy.duct_unlimited")
                  : Component.translatable("message.mekenthalpy.duct_target",
                        amount(DuctTile.stockTarget(Ducts.Medium.values()[menu.medium()], menu.step()))));
        } else if (menu.kind() == 3) {
            lines.add(Component.translatable(menu.step() == 0 ? "message.mekenthalpy.duct_first" : "message.mekenthalpy.duct_overflow"));
        }
        lines.add(Component.translatable((menu.flags() & 2) != 0 ? "message.mekenthalpy.duct_pending"
              : (menu.flags() & 1) != 0 ? "message.mekenthalpy.duct_paused" : "menu.mekenthalpy.duct_port_ready"));
        return lines;
    }

    private Component amount(int amount) {
        return switch (Ducts.Medium.values()[menu.medium()]) {
            case ITEM -> text("count", mekanism.common.util.text.TextUtils.format(amount));
            case FLUID -> Component.literal(mekanism.common.util.text.TextUtils.format(amount) + " mB");
            case ENERGY -> EnergyDisplay.of(amount).getTextComponent();
        };
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("menu.mekenthalpy.duct_port_" + key, args);
    }

    private boolean send(int id) {
        if (minecraft != null && minecraft.gameMode != null) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
        }
        return true;
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        super.drawForegroundText(graphics, mouseX, mouseY);
    }
}
