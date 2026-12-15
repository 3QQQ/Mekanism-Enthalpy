package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.GuiInsetElement;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** A Mekanism inset tab which yields to the host GUI, including controls added after addGenericTabs. */
@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public abstract class AdaptiveMachineTab<T> extends GuiInsetElement<T> {
    private static final int SIZE = 26;
    private static final int STEP = SIZE + 2;
    private static final int FIRST = 6;
    private final GuiMekanism<?> screen;
    private final int preferred;
    private Rect2i overlay;
    private int age;

    AdaptiveMachineTab(GuiMekanism<?> screen, T source, int preferred) {
        this(screen, source, preferred, screen.getGuiLeft() >= SIZE
                && coversSlot(screen, screen.getGuiLeft() + screen.getXSize(), screen.getGuiTop() + FIRST + 2 * STEP));
    }

    private AdaptiveMachineTab(GuiMekanism<?> screen, T source, int preferred, boolean leftSide) {
        super(null, screen, source, leftSide ? -SIZE : screen.getXSize(), preferred, SIZE, 18, leftSide);
        this.screen = screen;
        this.preferred = preferred;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof GuiMekanism<?> screen) {
            fitFactoryTabs(screen);
            for (var child : screen.children()) {
                if (child instanceof AdaptiveMachineTab<?> tab) tab.layout(true);
            }
        }
    }

    /** Only move clipped controls of a wide factory. Preserve native widgets, hitboxes
     * and all machine slots. The last right-hand column belongs to ME and MKE. */
    private static void fitFactoryTabs(GuiMekanism<?> screen) {
        if (screen instanceof FactoryProcessingScreen<?> || screen.getGuiLeft() >= SIZE
                && screen.getGuiLeft() + screen.getXSize() + SIZE <= screen.width
                || !(screen.getMenu() instanceof MekanismTileContainer<?> menu) || menu.getHotBarSlots().isEmpty()
                || !MekanismMachineSupport.isFactory(menu.getTileEntity())) return;
        var hotbar = menu.getHotBarSlots();
        int left = screen.getGuiLeft(), right = left + screen.getXSize();
        int bottom = screen.getGuiTop() + hotbar.getLast().y - 5 + SIZE;
        int firstX = left + hotbar.getFirst().x - 1, lastX = left + hotbar.getLast().x + 17;
        var tabs = new ArrayList<GuiElement>();
        for (var child : screen.children()) {
            if (child instanceof GuiElement tab && !(tab instanceof AdaptiveMachineTab<?>) && tab.visible
                    && (tab instanceof GuiInsetElement<?> || tab instanceof GuiEnergyTab)
                    && tab.getWidth() == SIZE && (tab.getX() < 0 || tab.getRight() > screen.width)) tabs.add(tab);
        }
        // Pack upwards from the hotbar. A sorting tab is taller than the other native tabs.
        tabs.sort(Comparator.comparingInt(GuiElement::getY).reversed());
        for (var tab : tabs) {
            boolean west = tab.getX() < 0;
            int start = west ? Math.max(0, left) + FIRST : Math.min(screen.width, right) - FIRST - SIZE - STEP;
            int rowCount = west ? 2 : 3;
            search: for (int x = start; west ? x + SIZE < firstX : x > lastX; x += west ? STEP : -STEP) {
                for (int row = 0; row < rowCount; row++) {
                    int y = bottom - row * STEP - tab.getHeight();
                    if (y < 0 || y + tab.getHeight() > screen.height || x < 0 || x + SIZE > screen.width) continue;
                    if (!free(screen, x, y, null) || !free(screen, x, y + tab.getHeight() - SIZE, null)) continue;
                    tab.move(x - tab.getX(), y - tab.getY());
                    break search;
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (visible) layout(age++ % 10 == 0);
    }

    /** Wide addon factories can be wider than the viewport minus the two native sidebars. */
    public static Rect2i compactArea(GuiMekanism<?> screen, boolean upper) {
        int right = screen.getGuiLeft() + screen.getXSize();
        if (right + SIZE <= screen.width || screen instanceof FactoryProcessingScreen<?> factory && factory.panelScale() < 1
                || !(screen.getMenu() instanceof MekanismContainer menu)
                || menu.getHotBarSlots().isEmpty()) return null;
        var last = menu.getHotBarSlots().getLast();
        int left = Math.min(screen.width, right) - SIZE - FIRST;
        int y = screen.getGuiTop() + last.y - 5 - (upper ? STEP : 0);
        if (left < screen.getGuiLeft() + last.x + 20 || y < 0 || y + SIZE > screen.height) return null;
        return new Rect2i(left, y, SIZE, SIZE);
    }

    /** Some screens, for example the chemical washer, put real container slots in the right sidebar. */
    public static Rect2i overlayArea(GuiMekanism<?> screen, int x, int y) {
        if (x + SIZE > screen.width) return compactArea(screen, true);
        if (!coversSlot(screen, x, y)) return null;
        int left = screen.getGuiLeft() - SIZE;
        if (left >= 0 && free(screen, left, y, null)) return new Rect2i(left, y, SIZE, SIZE);
        for (int row = FIRST; row + SIZE <= screen.getYSize(); row += STEP) {
            int top = screen.getGuiTop() + row;
            if (left >= 0 && free(screen, left, top, null)) return new Rect2i(left, top, SIZE, SIZE);
            if (free(screen, x, top, null)) return new Rect2i(x, top, SIZE, SIZE);
        }
        return null;
    }

    private void layout(boolean refresh) {
        if (refresh) overlay = Overlay.area(screen);
        int x = left ? screen.getGuiLeft() - SIZE : screen.getGuiLeft() + screen.getXSize();
        if (x + SIZE > screen.width) {
            var compact = compactArea(screen, false);
            if (compact != null) {
                x = compact.getX();
                if (place(x, compact.getY())) return;
            }
        }
        int top = screen.getGuiTop();
        int last = Math.min(screen.getYSize(), screen.height - top) - SIZE;
        // Prefer the regular rows. If a tall or offset widget breaks the grid, use an actual free gap.
        for (int row = preferred; row <= last; row += STEP) {
            if (place(x, top + row)) return;
        }
        for (int row = FIRST; row < preferred && row <= last; row += STEP) {
            if (place(x, top + row)) return;
        }
        for (int y = Math.max(0, top); y <= top + last; y++) {
            if (place(x, y)) return;
        }
        for (int y = Math.max(0, top + last + 1); y + SIZE <= screen.height; y++) {
            if (place(x, y)) return;
        }
        for (int y = top - 1; y >= 0; y--) {
            if (place(x, y)) return;
        }
        if (!left && x + STEP + SIZE <= screen.width) {
            for (int row = FIRST; row <= last; row += STEP) {
                if (place(x + STEP, top + row)) return;
            }
        }
    }

    private boolean place(int x, int y) {
        if (y < 0 || overlay != null && intersects(x, y, overlay.getX(), overlay.getY(), overlay.getWidth(), overlay.getHeight())) return false;
        if (!free(screen, x, y, this)) return false;
        // GuiElement.move updates both hit testing and Mekanism's relative render coordinates.
        if (getX() != x || getY() != y) move(x - getX(), y - getY());
        return true;
    }

    private static boolean free(GuiMekanism<?> screen, int x, int y, AdaptiveMachineTab<?> tab) {
        boolean later = tab == null;
        for (var child : screen.children()) {
            if (child == tab) {
                later = true;
            } else if (child instanceof AbstractWidget w && w.visible && !(later && w instanceof AdaptiveMachineTab<?>)
                    && intersects(x, y, w.getX(), w.getY(), w.getWidth(), w.getHeight())) {
                return false;
            }
        }
        return !coversSlot(screen, x, y);
    }

    private static boolean coversSlot(GuiMekanism<?> screen, int x, int y) {
        for (var slot : screen.getMenu().slots) {
            if (slot.x + 17 > x - screen.getGuiLeft() && slot.isActive()
                    && intersects(x, y, screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18)) return true;
        }
        return false;
    }

    private static boolean intersects(int x, int y, int left, int top, int width, int height) {
        return width > 0 && height > 0 && left < x + SIZE && left + width > x && top < y + SIZE && top + height > y;
    }

    // These are render-event overlays, not Screen children. Ask the addon for the same rectangles it supplies to JEI.
    private record Overlay(Method applies, Method bounds) {
        private static final Overlay PATTERN = find("MePatternWindowOverlay", "hasPatternTarget");
        private static final Overlay INTERFACE = find("MeInterfaceWindowOverlay", "isInterfaceMachine");

        private static Overlay find(String owner, String test) {
            if (!ModList.get().isLoaded("mekenergistics")) return null;
            try {
                var type = Class.forName("com.beipuo.mekenergistics.client.overlay." + owner);
                return new Overlay(type.getMethod(test, Screen.class), type.getMethod("jeiButtonArea", GuiMekanism.class));
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return null;
            }
        }

        private static Rect2i area(GuiMekanism<?> screen) {
            Rect2i pattern = PATTERN == null ? null : PATTERN.read(screen);
            return pattern != null || INTERFACE == null ? pattern : INTERFACE.read(screen);
        }

        private Rect2i read(GuiMekanism<?> screen) {
            try {
                if (Boolean.TRUE.equals(applies.invoke(null, screen)) && bounds.invoke(null, screen) instanceof Rect2i rect) return rect;
            } catch (ReflectiveOperationException | LinkageError ignored) {
                // A different addon version may not provide this overlay.
            }
            return null;
        }
    }
}
