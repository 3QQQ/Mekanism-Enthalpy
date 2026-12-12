package dev.mekenthalpy.client;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ComponentPolicy;
import dev.mekenthalpy.integration.thermal.MekPartClicks;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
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
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The component window from the NeoForge branch, using the slots supported by Forge. */
public final class MachineAugmentWindow extends GuiWindow {
    public static final Component TITLE = Component.translatable("menu.mekenthalpy.machine_components");
    private static final Component COMPATIBILITY = Component.translatable("menu.mekenthalpy.compatible_augments");
    private static final int WIDTH = 176;
    private static final int HEIGHT = 68;
    private static final int COMPONENT_ONLY_HEIGHT = 46;
    private static final int SLOT_MARGIN = 7;
    private static final int COMPONENT_Y = 23;
    private static final int COIL_Y = 46;
    private final MachineParts parts;
    private final MekanismButton help;
    private final List<GuiSlot> components = new ArrayList<>();
    private final List<GuiSlot> augments = new ArrayList<>();
    private final List<ItemStack> integralExamples = new ArrayList<>();
    private final List<ItemStack> examples = new ArrayList<>();
    private ComponentPolicy.Limits lastRules;
    private int page;
    private boolean showingCompatibility;

    private MachineAugmentWindow(GuiMekanism<?> gui, MekanismTileContainer<?> menu, MachineParts parts) {
        super(gui, windowLeft(gui, menu), 0, WIDTH, parts.trackedSockets() > 1 ? HEIGHT : COMPONENT_ONLY_HEIGHT, SelectedWindowData.UNSPECIFIED);
        this.parts = parts;
        interactionStrategy = InteractionStrategy.ALL;
        for (int index = 0; index < MachineParts.SOCKET_KEYS.size() - 1; index++) {
            components.add(addChild(socket(menu, index, true)));
            if (parts.trackedSockets() > 1) {
                augments.add(addChild(socket(menu, index, false)));
            }
        }
        refreshExamples();
        updateSlots();

        help = addChild(new MekanismButton(gui, relativeX + WIDTH - 19, relativeY + 4, 14, 13,
                Component.literal("?"), this::toggleCompatibility, (element, graphics, mouseX, mouseY) ->
                        gui.displayTooltips(graphics, mouseX, mouseY, showingCompatibility ? TITLE : COMPATIBILITY)));
    }

    private void toggleCompatibility() {
        ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
        page = (page + 1) % (1 + Math.max(1, (examples.size() + 4) / 5));
        showingCompatibility = page > 0;
        updateSlots();
        help.setMessage(Component.literal(page == 0 ? "?" : page * 5 < examples.size() ? ">" : "<"));
    }

    private static int windowLeft(GuiMekanism<?> gui, MekanismTileContainer<?> menu) {
        var hotbar = menu.getHotBarSlots();
        return hotbar.isEmpty() ? (gui.getXSize() - WIDTH) / 2 : hotbar.get(0).x - 1 - SLOT_MARGIN;
    }

    public static GuiInsetElement<MachineParts> tab(GuiMekanism<?> gui, MekanismTileContainer<?> menu,
                                                     MachineParts parts, int y) {
        var tab = new GuiInsetElement<MachineParts>(null, gui, parts, gui.getXSize(), y, 26, 18, false) {
            private final ItemStack icon = MekThermalPart.HARDENED.stack();

            @Override
            public void onClick(double mouseX, double mouseY, int button) {
                ((SocketClickState) gui).mekenthalpy$consumeSocketClick();
                var open = gui.getWindows().stream().filter(MachineAugmentWindow.class::isInstance).findFirst();
                if (open.isPresent()) {
                    open.get().close();
                } else {
                    gui.addWindow(new MachineAugmentWindow(gui, menu, dataSource));
                }
            }

            @Override
            protected void drawBackgroundOverlay(GuiGraphics graphics) {
                graphics.renderItem(icon, getButtonX() + 1, getButtonY() + 1);
            }

            @Override
            protected void drawButtonText(GuiGraphics graphics, int mouseX, int mouseY) {
                // The visible icon identifies this tab, while its message supplies narration.
            }

            @Override
            protected void colorTab(GuiGraphics graphics) {
                MekanismRenderer.color(graphics, SpecialColors.TAB_UPGRADE);
            }

            @Override
            public void renderToolTip(GuiGraphics graphics, int mouseX, int mouseY) {
                displayTooltips(graphics, mouseX, mouseY, TITLE);
            }
        };
        tab.setMessage(TITLE);
        return tab;
    }

    @Override
    public void tick() {
        super.tick();
        updateSlots();
    }

    private void refreshExamples() {
        lastRules = ComponentPolicy.limits();
        integralExamples.clear();
        examples.clear();
        for (var part : MekThermalPart.values()) {
            if (parts.listed(part) && !part.stack().isEmpty()) {
                (part.isComponent() ? integralExamples : examples).add(part.stack());
            }
        }
    }

    private void updateSlots() {
        if (lastRules != ComponentPolicy.limits()) {
            refreshExamples();
            page = 0;
            showingCompatibility = false;
            help.setMessage(Component.literal("?"));
        }
        setVisible(components, showingCompatibility ? integralExamples.size() : 1);
        setVisible(augments, showingCompatibility ? supportedAugments() : parts.visibleSockets() - 1);
    }

    private int supportedAugments() {
        return Math.min(5, examples.size() - 5 * (page - 1));
    }

    private ItemStack exampleAt(int index, int column) {
        if (index == 0) {
            return column < integralExamples.size() ? integralExamples.get(column) : ItemStack.EMPTY;
        }
        int example = (page - 1) * 5 + index - 1;
        return example < 0 || example >= examples.size() ? ItemStack.EMPTY : examples.get(example);
    }

    private static void setVisible(List<GuiSlot> row, int count) {
        for (int i = 0; i < row.size(); i++) {
            var slot = row.get(i);
            slot.visible = slot.active = i < count;
        }
    }

    private GuiSlot socket(MekanismTileContainer<?> menu, int column, boolean integral) {
        int index = integral ? 0 : column + 1;
        int x = relativeX + SLOT_MARGIN + column * 19;
        int y = relativeY + (integral ? COMPONENT_Y : COIL_Y);
        return new GuiSlot(integral ? SlotType.EXTRA : SlotType.NORMAL, gui(), x, y) {
            @Override
            public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
                super.drawBackground(graphics, mouseX, mouseY, partialTicks);
                if (!showingCompatibility && index > parts.componentTier()) {
                    graphics.fill(relativeX + 1, relativeY + 1, relativeX + 17, relativeY + 17, 0x65000000);
                }
            }
        }.stored(() -> showingCompatibility ? exampleAt(index, column) : parts.copyAt(index))
                .hover((element, graphics, mouseX, mouseY) -> gui().displayTooltips(graphics, mouseX, mouseY, tooltip(index, column)))
                .click((element, mouseX, mouseY) -> {
                    ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
                    if (!showingCompatibility && index < parts.visibleSockets() && (!menu.getCarried().isEmpty() || !parts.copyAt(index).isEmpty())) {
                        MekPartClicks.send(menu.containerId, index);
                    }
                    return true;
                }).setRenderHover(true);
    }

    private List<Component> tooltip(int index, int column) {
        var stack = showingCompatibility ? exampleAt(index, column) : parts.copyAt(index);
        var part = MekThermalPart.forStack(stack);
        if (part != null) {
            return showingCompatibility ? List.of(stack.getHoverName(), parts.describe(part))
                    : List.of(stack.getHoverName(), parts.describe(part), Component.translatable("menu.mekenthalpy.part_remove"));
        }
        return List.of(Component.translatable(index == 0 ? "menu.mekenthalpy.integral_component" : "menu.mekenthalpy.augment_socket"),
                Component.translatable(index > parts.componentTier() ? "message.mekenthalpy.component_required" : "menu.mekenthalpy.part_insert"));
    }

    @Override
    protected int getTitlePadEnd() {
        return 22;
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderForeground(graphics, mouseX, mouseY);
        if (showingCompatibility && integralExamples.isEmpty() && examples.isEmpty()) {
            drawTitleText(graphics, COMPATIBILITY, 5);
            drawScaledTextScaledBound(graphics, Component.translatable("message.mekenthalpy.pack_restriction"),
                    relativeX + SLOT_MARGIN, relativeY + COMPONENT_Y + 5, 0xFF404040, WIDTH - 2 * SLOT_MARGIN, 1);
            return;
        }
        drawTitleText(graphics, showingCompatibility ? COMPATIBILITY : TITLE, 5);
        label(graphics, "integral_component", COMPONENT_Y, showingCompatibility ? integralExamples.size() : 1);
        if (!augments.isEmpty() && (showingCompatibility ? !examples.isEmpty() : parts.visibleSockets() > 1)) {
            label(graphics, "augment_socket", COIL_Y, showingCompatibility ? supportedAugments() : parts.visibleSockets() - 1);
        }
    }

    private void label(GuiGraphics graphics, String name, int y, int slots) {
        int x = SLOT_MARGIN + slots * 19 + 4;
        drawScaledTextScaledBound(graphics, Component.translatable("menu.mekenthalpy." + name),
                relativeX + x, relativeY + y + 5, 0xFF404040, WIDTH - x - 6, 1);
    }

    public interface SocketClickState {
        void mekenthalpy$consumeSocketClick();
    }
}
