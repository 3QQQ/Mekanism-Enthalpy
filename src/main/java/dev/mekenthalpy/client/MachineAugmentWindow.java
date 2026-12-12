package dev.mekenthalpy.client;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.MekPartClicks;
import dev.mekenthalpy.integration.thermal.MekThermalPart;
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
    private boolean showingCompatibility;

    private MachineAugmentWindow(GuiMekanism<?> gui, MekanismTileContainer<?> menu, MachineParts parts) {
        super(gui, windowLeft(gui, menu), 0, WIDTH, parts.slots() > 1 ? HEIGHT : COMPONENT_ONLY_HEIGHT, SelectedWindowData.UNSPECIFIED);
        this.parts = parts;
        interactionStrategy = InteractionStrategy.ALL;
        addChild(socket(menu, MekThermalPart.HARDENED, COMPONENT_Y, SlotType.EXTRA));
        if (parts.slots() > 1) {
            addChild(socket(menu, MekThermalPart.STORAGE_COIL, COIL_Y, SlotType.NORMAL));
        }

        help = addChild(new MekanismButton(gui, relativeX + WIDTH - 19, relativeY + 4, 14, 13,
                Component.literal("?"), this::toggleCompatibility, (element, graphics, mouseX, mouseY) ->
                        gui.displayTooltips(graphics, mouseX, mouseY, showingCompatibility ? TITLE : COMPATIBILITY)));
    }

    private void toggleCompatibility() {
        ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
        showingCompatibility = !showingCompatibility;
        help.setMessage(Component.literal(showingCompatibility ? "<" : "?"));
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

    private GuiSlot socket(MekanismTileContainer<?> menu, MekThermalPart part, int y, SlotType type) {
        int index = part.socket();
        ItemStack candidate = part.stack();
        return new GuiSlot(type, gui(), relativeX + SLOT_MARGIN, relativeY + y) {
            @Override
            public void drawBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
                super.drawBackground(graphics, mouseX, mouseY, partialTicks);
                if (!showingCompatibility && part == MekThermalPart.STORAGE_COIL && parts.copyAt(index).isEmpty()
                        && parts.copyAt(MekThermalPart.HARDENED.socket()).isEmpty()) {
                    graphics.fill(relativeX + 1, relativeY + 1, relativeX + 17, relativeY + 17, 0x65000000);
                }
            }
        }.stored(() -> showingCompatibility ? candidate : parts.copyAt(index))
                .hover((element, graphics, mouseX, mouseY) -> gui().displayTooltips(graphics, mouseX, mouseY, tooltip(part, candidate)))
                .click((element, mouseX, mouseY) -> {
                    ((SocketClickState) gui()).mekenthalpy$consumeSocketClick();
                    if (!showingCompatibility && (!menu.getCarried().isEmpty() || !parts.copyAt(index).isEmpty())) {
                        MekPartClicks.send(menu.containerId, index);
                    }
                    return true;
                }).setRenderHover(true);
    }

    private List<Component> tooltip(MekThermalPart part, ItemStack candidate) {
        var description = parts.describe(part);
        if (showingCompatibility) {
            return List.of(candidate.getHoverName(), description);
        }
        var installed = parts.copyAt(part.socket());
        if (!installed.isEmpty()) {
            return List.of(installed.getHoverName(), description, Component.translatable("menu.mekenthalpy.part_remove"));
        }
        boolean needsComponent = part == MekThermalPart.STORAGE_COIL && parts.copyAt(MekThermalPart.HARDENED.socket()).isEmpty();
        return List.of(candidate.getHoverName(), Component.translatable(needsComponent
                ? "message.mekenthalpy.component_required" : "menu.mekenthalpy.part_insert"));
    }

    @Override
    protected int getTitlePadEnd() {
        return 22;
    }

    @Override
    public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderForeground(graphics, mouseX, mouseY);
        drawTitleText(graphics, showingCompatibility ? COMPATIBILITY : TITLE, 5);
        graphics.drawString(gui().getFont(), Component.translatable("menu.mekenthalpy.integral_component"),
                relativeX + 30, relativeY + COMPONENT_Y + 5, 0xFF404040, false);
        if (parts.slots() > 1) {
            graphics.drawString(gui().getFont(), Component.translatable("menu.mekenthalpy.augment_socket"),
                    relativeX + 30, relativeY + COIL_Y + 5, 0xFF404040, false);
        }
    }

    public interface SocketClickState {
        void mekenthalpy$consumeSocketClick();
    }
}
