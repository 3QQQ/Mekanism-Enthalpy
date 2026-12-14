package dev.mekenthalpy.client;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.VeinResonatorItem;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import dev.mekenthalpy.menu.MachineAugmentControl;
import dev.mekenthalpy.menu.MachineAugmentPreview;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.upgrade.UpgradeTooltips;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import mekanism.client.SpecialColors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.GuiInsetElement;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MachineAugmentWindow extends GuiWindow {
    private static final Component TITLE = Component.translatable("menu.mekenthalpy.machine_components");
    private static final Component COMPATIBILITY_TITLE = Component.translatable("menu.mekenthalpy.compatible_augments");
    private static final int SLOT_SIZE = 18;
    private static final int SLOT_MARGIN = 7;
    private static final int WIDTH = 2 * SLOT_MARGIN + MachineUpgrades.AUGMENT_SLOT_COUNT * SLOT_SIZE;
    private static final int HEIGHT = 70;
    private static final int TITLE_PADDING = 24;
    private static final int INTEGRAL_Y = 21;
    private static final int SOCKET_Y = HEIGHT - SLOT_MARGIN - SLOT_SIZE;
    private final int menuId;
    private final MachineAugmentControl.View parts;
    private final List<GuiSlot> sockets = new ArrayList<>();
    private final GuiSlot experience;
    private final GuiAugmentCatalogue catalogue;
    private final MekanismButton compatibilityButton;
    private final boolean trackMinerCounts;
    private final TileEntityDigitalMiner miner;
    private boolean showingCompatibility;

    private MachineAugmentWindow(IGuiWrapper gui, MekanismTileContainer<?> menu, MachineAugmentControl.View parts) {
        super(gui, windowLeft(gui, menu), 0, WIDTH, HEIGHT, SelectedWindowData.UNSPECIFIED);
        menuId = menu.containerId;
        this.parts = parts;
        interactionStrategy = InteractionStrategy.ALL;
        sockets.add(addChild(createSocket(menu, parts, 0, SLOT_MARGIN, INTEGRAL_Y, SlotType.EXTRA)));
        for (int index = 1; index < MachineAugmentControl.PARTS; index++) {
            SlotType type = index == MachineAugmentControl.EJECTION_PART ? SlotType.OUTPUT : SlotType.NORMAL;
            sockets.add(addChild(createSocket(menu, parts, index, SLOT_MARGIN + (index - 1) * SLOT_SIZE, SOCKET_Y, type)));
        }
        experience = addChild(experienceSlot(menu, parts));
        catalogue = addChild(new GuiAugmentCatalogue(gui, relativeX + SLOT_MARGIN, relativeY + SOCKET_Y - SLOT_SIZE, parts));
        compatibilityButton = addChild(new MekanismButton(gui, relativeX + WIDTH - SLOT_MARGIN - 16, relativeY + 4, 14, 13,
                Component.literal("?"), (element, mouseX, mouseY) -> {
                    ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
                    showCompatibility(!showingCompatibility);
                    return true;
                }, null));
        compatibilityButton.setTooltip(Tooltip.create(COMPATIBILITY_TITLE));
        // Miner socket tooltips and the catalogue need the same tier-dependent limits.
        miner = menu.getTileEntity() instanceof TileEntityDigitalMiner digital ? digital : null;
        trackMinerCounts = miner != null;
        if (trackMinerCounts) trackCompatibility(true);
    }

    private void trackCompatibility(boolean open) {
        parts.clearCompatibility();
        PacketDistributor.sendToServer(new MachineAugmentControl.CompatibilityPage(menuId, open));
    }

    private void showCompatibility(boolean show) {
        showingCompatibility = show;
        if (!trackMinerCounts) trackCompatibility(show);
        sockets.forEach(socket -> socket.visible = !show);
        experience.visible = !show && parts.preview().experience() > 0;
        catalogue.setOpen(show);
        compatibilityButton.setMessage(Component.literal(show ? "<" : "?"));
        compatibilityButton.setTooltip(Tooltip.create(show ? TITLE : COMPATIBILITY_TITLE));
    }

    @Override
    public void close() {
        if (showingCompatibility) {
            showCompatibility(false);
        }
        if (trackMinerCounts) trackCompatibility(false);
        super.close();
    }

    @Override
    protected int getTitlePadStart() {
        return TITLE_PADDING;
    }

    @Override
    protected int getTitlePadEnd() {
        return TITLE_PADDING;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        boolean inside = isMouseOver(mouseX, mouseY);
        if (inside && showingCompatibility && (button == 0 || button == 1)) {
            ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
        }
        return super.mouseClicked(mouseX, mouseY, button) || inside;
    }

    private static int windowLeft(IGuiWrapper gui, MekanismTileContainer<?> menu) {
        var hotbar = menu.getHotBarSlots();
        return hotbar.isEmpty() ? (gui.getXSize() - WIDTH) / 2 : hotbar.getFirst().x - 1 - SLOT_MARGIN;
    }

    public static GuiInsetElement<MachineAugmentControl.View> tab(GuiMekanism<?> gui, MekanismTileContainer<?> menu,
                                                                 MachineAugmentControl.View parts, int y) {
        var tab = new GuiInsetElement<MachineAugmentControl.View>(null, gui, parts, gui.getXSize(), y, 26, 18, false) {
            private final ItemStack icon = EnthalpyItems.HARDENED_INTEGRAL_COMPONENT.toStack();

            private GuiWindow componentWindow() {
                return gui.getWindows().stream().filter(MachineAugmentWindow.class::isInstance).findFirst().orElse(null);
            }

            @Override
            public void tick() {
                super.tick();
                boolean show = dataSource.showTab();
                if (visible && !show) {
                    var open = componentWindow();
                    if (open != null) open.close();
                }
                visible = show;
            }

            @Override
            public void onClick(double mouseX, double mouseY, int button) {
                var open = componentWindow();
                if (open == null) {
                    gui.addWindow(new MachineAugmentWindow(gui, menu, dataSource));
                } else {
                    open.close();
                }
            }

            @Override
            protected void drawBackgroundOverlay(GuiGraphics graphics) {
                gui.renderItem(graphics, icon, getButtonX() + 1, getButtonY() + 1);
            }

            @Override
            protected void drawButtonText(GuiGraphics graphics, int mouseX, int mouseY) {
                // Keep the message for narration while rendering only the item icon on the tab.
            }

            @Override
            protected void colorTab(GuiGraphics graphics) {
                MekanismRenderer.color(graphics, SpecialColors.TAB_UPGRADE);
            }
        };
        tab.setMessage(TITLE);
        tab.setTooltip(Tooltip.create(TITLE));
        tab.visible = parts.showTab();
        return tab;
    }

    private GuiSlot createSocket(MekanismTileContainer<?> menu, MachineAugmentControl.View parts, int index, int x, int y, SlotType type) {
        return new GuiSlot(type, gui(), relativeX + x, relativeY + y) {
            @Override
            public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
                super.drawBackground(graphics, mouseX, mouseY, partialTicks);
                if (!parts.usable(index) && parts.part(index).isEmpty()) {
                    graphics.fill(relativeX + 1, relativeY + 1, relativeX + 17, relativeY + 17, 0x65000000);
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                if (button == 1 && visible && menu.getCarried().isEmpty() && isFilterSocket(index, parts.part(index))) {
                    // GuiSlot is inactive as a widget and handles clicks using the inset bounds.
                    int inset = borderSize();
                    if (mouseX >= getX() + inset && mouseX < getRight() - inset
                            && mouseY >= getY() + inset && mouseY < getBottom() - inset) {
                        ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
                        PacketDistributor.sendToServer(new MachineAugmentControl.PartClick(menu.containerId, index, true));
                        return true;
                    }
                }
                return super.mouseClicked(mouseX, mouseY, button);
            }
        }.stored(() -> parts.part(index)).hover(slot -> socketTooltip(menu, parts, index)).click((slot, mouseX, mouseY) -> {
            ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
            if (!menu.getCarried().isEmpty() || !parts.part(index).isEmpty()) {
                PacketDistributor.sendToServer(new MachineAugmentControl.PartClick(menu.containerId, index, false));
            }
            return true;
        });
    }

    public interface SocketClickState {
        void mekenthalpy$consumeSocketClick();
    }

    private static boolean isFilterSocket(int index, ItemStack part) {
        return index > 0 && index < MachineAugmentControl.EJECTION_PART && part.getItem() instanceof IngressFilterItem;
    }

    private GuiSlot experienceSlot(MekanismTileContainer<?> menu, MachineAugmentControl.View parts) {
        var icon = new ItemStack(Items.EXPERIENCE_BOTTLE);
        var button = new GuiSlot(SlotType.NORMAL, gui(), relativeX + WIDTH - SLOT_MARGIN - SLOT_SIZE, relativeY + INTEGRAL_Y) {
            @Override
            public void tick() {
                super.tick();
                visible = !showingCompatibility && parts.preview().experience() > 0;
            }
        }.stored(() -> icon).hover(slot -> List.of(Component.translatable("menu.mekenthalpy.reclaimer_experience",
                parts.preview().experience()))).click((slot, mouseX, mouseY) -> {
            if (!slot.visible || parts.preview().experience() <= 0) return false;
            ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
            PacketDistributor.sendToServer(new MachineAugmentControl.ExperienceClaim(menu.containerId));
            return true;
        });
        button.visible = parts.preview().experience() > 0;
        return button;
    }

    private static List<Component> socketTooltip(MekanismTileContainer<?> menu, MachineAugmentControl.View parts, int index) {
        var item = parts.part(index);
        String key = slotHint(parts, index);
        if (index > 0 && !item.isEmpty() && parts.usable(index) && !parts.active(index)
                && menu.getTileEntity() instanceof TileEntityDigitalMiner miner) {
            key = VeinControls.standbyHint(miner, item, key);
        }
        var hint = Component.translatable(key);
        if (item.isEmpty()) {
            if (index == MachineAugmentControl.EJECTION_PART) {
                var title = Component.translatable("menu.mekenthalpy.ejection_socket");
                return parts.usable(index) ? List.of(title) : List.of(title, hint);
            }
            return List.of(hint);
        }
        if (index != 0 || !parts.usable(index)) {
            var lines = new ArrayList<Component>();
            lines.add(item.getHoverName());
            lines.add(hint);
            if (item.getItem() instanceof VeinResonatorItem) {
                var view = menu.getTileEntity() instanceof TileEntityDigitalMiner miner ? MinerBridge.of(miner).client() : null;
                if (view != null && view.outsideRange()) {
                    lines.set(1, dev.mekenthalpy.miner.VirtualMining.text("local_distance").withStyle(net.minecraft.ChatFormatting.RED));
                    lines.add(view.rangeDetails().copy().withStyle(net.minecraft.ChatFormatting.GOLD));
                }
                VeinResonatorItem.bindingDetails(item, lines, view != null && view.source().bound() ? view.source().minerals() : List.of());
            }
            if (index > 0 && parts.active(index) && menu.getTileEntity() instanceof TileEntityDigitalMiner miner) {
                VeinControls.addActiveEffect(lines, miner, item);
            }
            if (parts.active(index) && item.is(EnthalpyItems.MULTI_SOURCE_AUGMENT.get())) {
                lines.add(metric("device_rate", parts.preview().capacity()).copy().withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            if (parts.active(index) && item.is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())
                    && (parts.preview().mode() == MachineAugmentPreview.Mode.RATE_AND_TANK
                    || parts.preview().mode() == MachineAugmentPreview.Mode.TANK_ONLY)) {
                lines.add(metric("device_tank", parts.preview().usage()).copy().withStyle(net.minecraft.ChatFormatting.AQUA));
            }
            var options = parts.compatibleAugments();
            var installed = options == null || !(menu.getTileEntity() instanceof TileEntityDigitalMiner) ? null
                    : options.stream().filter(entry -> entry.item().equals(BuiltInRegistries.ITEM.getKey(item.getItem()))).findFirst().orElse(null);
            for (var line : UpgradeTooltips.details(item)) {
                if (line.getContents() instanceof TranslatableContents target
                        && (target.getKey().equals("tooltip.mekenthalpy.stat.machines_with_examples")
                        || target.getKey().equals("tooltip.mekenthalpy.stat.equipment"))) continue;
                if (installed != null && line.getContents() instanceof TranslatableContents stat
                        && stat.getKey().equals("tooltip.mekenthalpy.stat.install_limit")) {
                    lines.add(Component.translatable("menu.mekenthalpy.compatible_copies", installed.installed(), installed.limit())
                            .withStyle(line.getStyle()));
                } else {
                    lines.add(line);
                }
            }
            if (isFilterSocket(index, item)) {
                lines.add(Component.translatable("menu.mekenthalpy.edit_installed_filter"));
            }
            return lines;
        }
        var preview = parts.preview();
        var lines = new ArrayList<Component>();
        lines.add(item.getHoverName());
        int sockets = preview.sockets() + (preview.ejectionSocket() ? 1 : 0);
        lines.add(Component.translatable("menu.mekenthalpy.socket_count", Integer.bitCount(preview.activeMask()), sockets));
        switch (preview.mode()) {
            case PROCESSOR -> addMetrics(lines, preview, "capacity", "energy");
            case ENERGY_CUBE -> addMetrics(lines, preview, "capacity", "energy_transfer");
            case STORAGE_BIN -> lines.add(metric("bin_capacity", preview.capacity()));
            case STORAGE_TANK -> lines.add(metric("tank_capacity", preview.capacity()));
            case RATE_AND_TANK -> addMetrics(lines, preview, "device_rate", "device_tank");
            case WORKBENCH -> addMetrics(lines, preview, "device_rate", "capacity");
            case RATE_ONLY -> lines.add(metric("device_rate", preview.capacity()));
            case TANK_ONLY -> lines.add(metric("device_tank", preview.usage()));
            case GENERATOR_STORAGE, MINER -> lines.add(metric("capacity", preview.capacity()));
            case REACTOR_COOLANT -> addMetrics(lines, preview, "device_tank", "chemical_capacity");
            case GENERATOR -> {
                lines.add(metric("fuel_duration", preview.fuelDuration()));
                lines.add(metric("generator_export", preview.export()));
            }
            case GENERATOR_OUTPUT -> {
                lines.add(metric("capacity", preview.capacity()));
                lines.add(metric("generator_export", preview.export()));
            }
        }
        lines.add(hint);
        return lines;
    }

    private static void addMetrics(List<Component> lines, MachineAugmentPreview preview, String primary, String secondary) {
        lines.add(metric(primary, preview.capacity()));
        lines.add(metric(secondary, preview.usage()));
    }

    private static Component metric(String type, int value) {
        return Component.translatable("menu.mekenthalpy.machine_metric", Component.translatable("menu.mekenthalpy." + type),
                Component.translatable("menu.mekenthalpy.percent", BigDecimal.valueOf(value, 1).stripTrailingZeros().toPlainString()));
    }

    private static String slotHint(MachineAugmentControl.View parts, int index) {
        if (!parts.part(index).isEmpty()) {
            if (index > 0 && (parts.preview().standbyMask() & (1 << (index - 1))) != 0) {
                if (parts.part(index).is(EnthalpyItems.CYCLICAL_PROCESSING_AUGMENT.get())) return "menu.mekenthalpy.no_cycle_route";
                if (index == MachineAugmentControl.EJECTION_PART) return "menu.mekenthalpy.no_ejection";
                if (parts.part(index).is(EnthalpyItems.MULTI_SOURCE_AUGMENT.get())) return "menu.mekenthalpy.no_extra_sources";
                if (parts.part(index).is(EnthalpyItems.FLUID_CAPACITY_AUGMENT.get())) return "menu.mekenthalpy.tank_at_limit";
                return parts.preview().mode() == MachineAugmentPreview.Mode.STORAGE_TANK
                        ? "menu.mekenthalpy.tank_at_limit" : "menu.mekenthalpy.capacity_covered";
            }
            return index == 0 ? "menu.mekenthalpy.component_remove"
                    : parts.active(index) ? "menu.mekenthalpy.augment_active" : "menu.mekenthalpy.augment_paused";
        }
        if (!parts.usable(index)) {
            if (index > 0 && parts.part(0).isEmpty() && !parts.preview().recoveryOnly()) return "message.mekenthalpy.install.component_required";
            return index == 0 ? "menu.mekenthalpy.recovery_only" : "menu.mekenthalpy.socket_locked";
        }
        return index == 0 ? "menu.mekenthalpy.component_ready" : "menu.mekenthalpy.socket_ready";
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderForeground(graphics, mouseX, mouseY);
        drawTitleText(graphics, showingCompatibility ? COMPATIBILITY_TITLE : TITLE, 6);
        if (!showingCompatibility) {
            boolean outside = miner != null && MinerBridge.of(miner).client().outsideRange();
            var label = Component.translatable(outside ? "miner.mekenthalpy.local_distance" : "menu.mekenthalpy.integral_component");
            graphics.drawString(font(), label, relativeX + SLOT_MARGIN + SLOT_SIZE + 5,
                    relativeY + INTEGRAL_Y + 5, outside ? 0xFF9F1414 : 0xFF404040, false);
        }
    }
}
