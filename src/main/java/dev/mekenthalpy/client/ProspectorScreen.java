package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.miner.MineralShare;
import dev.mekenthalpy.miner.ProspectorSurvey;
import dev.mekenthalpy.miner.ProspectorSurvey.Cell;
import dev.mekenthalpy.miner.ProspectorSurvey.Result;
import dev.mekenthalpy.miner.VeinCatalogue;
import dev.mekenthalpy.miner.VeinResonatorItem;
import dev.mekenthalpy.miner.VeinSources;
import dev.mekenthalpy.miner.VirtualMining;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mekanism.client.SpecialColors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiUtils;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.GuiInnerScreen;
import mekanism.common.util.MekanismUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.network.PacketDistributor;

import static dev.mekenthalpy.miner.VirtualMining.text;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ProspectorScreen extends Screen {
    private static final int WIDTH = 316, HEIGHT = 202, MAP = 7;
    private static final int LIST = 181, LIST_WIDTH = 129, FIRST_ROW = 31, ROW_H = 18, ROWS = 8;
    private static final int TOOLBAR = 179;
    private static final ResourceLocation HOLDER = MekanismUtils.getResource(MekanismUtils.ResourceType.GUI, "holder_left.png");
    private static boolean dark = true;
    private static Target target;

    private record Target(ResourceLocation dimension, BlockPos pos, String label) {}
    private record Legend(ResourceLocation id, Component name, ItemStack icon, int color, int count) {}

    private Result data;
    private int left, top, selected = -1, scroll;
    private boolean products;
    private EditBox search;
    private ResourceLocation filter;
    private List<Legend> legend = List.of();
    private final Map<ResourceLocation, Integer> tints = new HashMap<>();
    private final Map<ResourceLocation, Integer> veinColors = new LinkedHashMap<>();
    private static final int[] SIGNS = {-1, 1};
    private final ProspectorMap map = new ProspectorMap();
    private final BitSet visibleCells = new BitSet();
    private Button waypoint;
    private Button bind;
    private Component status = Component.empty();
    private boolean draggingBar;
    private int grabOffset;
    private int detailPoint = -1;
    private int detailOffset;

    private ProspectorScreen(Result data) {
        super(text("scanner"));
        this.data = data;
        // Assign IE colours in recipe order, independent of which region finished first
        // or whether the player opened the MKE legend before switching sources.
        VeinCatalogue.client().stream().filter(VeinCatalogue.Card::ie).map(VeinCatalogue.Card::id)
                .distinct().sorted().forEach(this::veinColor);
        products = data.source().equals(VeinSources.MKE);
    }

    @SubscribeEvent
    public static void update(ClientTickEvent.Post e) {
        var next = ProspectorSurvey.poll();
        var mc = Minecraft.getInstance();
        if (next == null || mc.level == null || mc.player == null || !mc.level.dimension().location().equals(next.dimension())) return;
        if (mc.screen instanceof ProspectorScreen screen) {
            if (next.open() || next.key() == screen.data.key()) screen.accept(next);
        } else if (next.open() && mc.player.isHolding(EnthalpyItems.VEIN_PROSPECTOR.get())) {
            mc.setScreen(new ProspectorScreen(next));
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        target = null;
        ProspectorSurvey.poll();
    }

    @SubscribeEvent
    public static void guidance(RenderGuiEvent.Post e) {
        var mc = Minecraft.getInstance();
        if (target == null || mc.level == null || mc.player == null || mc.screen != null || mc.options.hideGui
                || !mc.level.dimension().location().equals(target.dimension)
                || !mc.player.isHolding(s -> s.is(EnthalpyItems.VEIN_PROSPECTOR.get()) || s.getItem() instanceof VeinResonatorItem)) return;
        var graphics = e.getGuiGraphics();
        var line = Component.literal(target.label + "   ").append(distance(mc.player.blockPosition(), target.pos));
        int x = graphics.guiWidth() / 2;
        int w = mc.font.width(line) / 2 + 5;
        graphics.fill(x - w, 6, x + w, 21, 0xBE10191B);
        graphics.drawCenteredString(mc.font, line, x, 10, 0xFF7EF4D6);
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        boolean tabs = left >= 26;
        int x = tabs ? -21 : 6;
        button(x, tabs ? 10 : TOOLBAR, 18, text(dark ? "scan_light" : "scan_dark"), Icon.SUN, () -> {
            dark = !dark;
            rebuildWidgets();
        });
        button(tabs ? x : 25, tabs ? 38 : TOOLBAR, 18, text("scan_refresh"), Icon.REFRESH, () -> request(ProspectorSurvey.REFRESH));
        boolean layers = VeinSources.MKE.equals(data.source());
        if (layers) {
            var layer = button(tabs ? x : 44, tabs ? 66 : TOOLBAR, 18,
                    text(data.basic() ? "base" : "special"), data.basic() ? Icon.BASE : Icon.SPECIAL,
                    () -> request(ProspectorSurvey.LAYER));
            layer.setTooltip(Tooltip.create(text("scan_layer", text(data.basic() ? "base" : "special"))));
        }
        int sourceX = tabs ? 6 : layers ? 63 : 44;
        int separator = tabs ? 104 : 119;
        var source = button(sourceX, TOOLBAR, separator - sourceX - 2, VeinSources.title(data.source()), Icon.SOURCE,
                () -> request(ProspectorSurvey.NEXT));
        source.active = data.switchable();
        source.setTooltip(Tooltip.create(text("scan_source_hint", data.size(), data.width())));
        var kind = button(separator, TOOLBAR, 177 - separator, text(products ? "scan_materials" : "scan_veins"), Icon.LIST, () -> {
            products = !products;
            filter = null;
            scroll = 0;
            rebuildWidgets();
        });
        kind.setTooltip(Tooltip.create(text(data.projected() ? "scan_ie_hint" : "scan_legend_hint")));
        String query = search == null ? "" : search.getValue();
        search = addRenderableWidget(new EditBox(font, left + LIST + 5, top + 11, LIST_WIDTH - 19, 12, text("scan_find")));
        search.setBordered(false);
        search.setTextColor(SpecialColors.TEXT_SCREEN.argb());
        search.setHint(text("scan_find").withStyle(ChatFormatting.GRAY));
        search.setMaxLength(50);
        search.setValue(query);
        search.setResponder(value -> {
            scroll = 0;
            filter = null;
            rebuildList();
        });
        waypoint = button(LIST, TOOLBAR, 59, text("scan_guide"), Icon.GUIDE, this::guide);
        waypoint.setTooltip(Tooltip.create(text(data.projected() ? "scan_column_hint" : "scan_route_hint")));
        bind = button(LIST + 61, TOOLBAR, LIST_WIDTH - 61, text("scan_link"), Icon.LINK, () -> {
            if (selected >= 0) request(selected);
        });
        bind.setTooltip(Tooltip.create(text(data.strict() ? "scan_restricted" : "scan_remote_only")));
        rebuildList();
    }

    private enum Icon { SUN, REFRESH, BASE, SPECIAL, SOURCE, LIST, GUIDE, LINK }

    private Button button(int x, int y, int w, Component name, Icon icon, Runnable action) {
        var widget = new Button(left + x, top + y, w, 18, name, button -> action.run(), java.util.function.Supplier::get) {
            @Override
            protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
                int xx = getX(), yy = getY();
                drawButton(g, xx, yy, getWidth(), getHeight(), active, active && isHoveredOrFocused());
                int ink = (active ? SpecialColors.TEXT_ACTIVE_BUTTON : SpecialColors.TEXT_INACTIVE_BUTTON).argb();
                if (icon == Icon.SUN || icon == Icon.REFRESH || icon == Icon.BASE || icon == Icon.SPECIAL) {
                    glyph(g, xx + 3, yy + 3, icon, ink);
                    return;
                }
                int textWidth = font.width(name);
                boolean showIcon = textWidth + 20 <= getWidth();
                int start = xx + (getWidth() - textWidth - (showIcon ? 16 : 0)) / 2;
                if (showIcon) glyph(g, start, yy + 3, icon, ink);
                if (textWidth <= getWidth() - 6) g.drawString(font, name, start + (showIcon ? 16 : 0), yy + 5, ink, true);
                else renderScrollingString(g, font, name, xx + 3, yy + 1, xx + getWidth() - 3, yy + getHeight(), ink);
            }
        };
        if (w == 18) widget.setTooltip(Tooltip.create(name));
        return addRenderableWidget(widget);
    }

    private void accept(Result next) {
        boolean reset = data.key() != next.key();
        boolean switched = !data.source().equals(next.source()) || data.basic() != next.basic();
        if (ProspectorSurvey.ENDED.equals(next.notice())) {
            minecraft.player.displayClientMessage(text(ProspectorSurvey.ENDED), true);
            onClose();
            return;
        }
        if (ProspectorSurvey.RESCAN.equals(next.notice())) {
            data = next;
            selected = detailPoint = -1;
            status = text(ProspectorSurvey.RESCAN);
            rebuildList();
            request(ProspectorSurvey.REFRESH);
            return;
        }
        data = reset ? next : data.append(next);
        if (reset) {
            selected = detailPoint = -1;
            status = next.notice().isEmpty() ? Component.empty() : text(next.notice());
            if (switched) {
                products = data.source().equals(VeinSources.MKE);
                filter = null;
                scroll = 0;
                search.setValue("");
            }
            rebuildWidgets();
            return;
        }
        if (!next.notice().isEmpty()) status = text(data.basic() && "scan_bound".equals(next.notice()) ? "scan_base_bound" : next.notice());
        if (!next.projected() || !next.cells().isEmpty() || !next.traces().isEmpty() || "scan_unavailable".equals(next.notice())) {
            rebuildList();
        }
    }

    @Override
    public void removed() {
        map.close();
        super.removed();
    }

    private void request(int action) {
        PacketDistributor.sendToServer(new ProspectorSurvey.Request(data.key(), action));
    }

    @Override
    public void onClose() {
        request(ProspectorSurvey.CLOSE);
        super.onClose();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void tick() {
        if (minecraft.player == null || !minecraft.player.isHolding(EnthalpyItems.VEIN_PROSPECTOR.get())) onClose();
    }

    private Component name(Cell cell) {
        if (cell.shares().size() > 1) return MineralShare.summary(cell.shares());
        return VeinSources.deposit(data.source(), cell.deposit(), cell.label());
    }

    private static Component ore(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id).getDescription();
    }

    private static Component distance(BlockPos player, BlockPos pos) {
        int dx = pos.getX() - player.getX(), dz = pos.getZ() - player.getZ();
        int direction = Math.floorMod((int) Math.round(Math.atan2(dx, -dz) * 4 / Math.PI), 8);
        return dx == 0 && dz == 0 ? text("scan_here") : text("scan_distance", text("direction_" + direction), Math.round(Math.hypot(dx, dz)));
    }

    private boolean matchesVein(Cell cell, String query) {
        return contains(name(cell), cell.deposit(), query)
                || cell.shares().stream().anyMatch(m -> contains(VirtualMining.mineralName(m.id()), m.id(), query));
    }

    private static boolean contains(Component text, ResourceLocation id, String query) {
        return text.getString().toLowerCase(Locale.ROOT).contains(query) || id.toString().contains(query);
    }

    private void rebuildList() {
        visibleCells.clear();
        var entries = new LinkedHashMap<ResourceLocation, Legend>();
        var query = search.getValue().strip().toLowerCase(Locale.ROOT);
        List<List<ProspectorMap.Pigment>> pigments = new ArrayList<>();
        for (var cell : data.cells()) {
            var dots = new ArrayList<ProspectorMap.Pigment>();
            pigments.add(dots);
            if (!cell.present()) continue;
            if (products) {
                if (data.projected() && cell.remaining() == 0) continue;
                boolean all = query.isEmpty() || matchesVein(cell, query);
                for (var output : cell.products()) {
                    var id = output.item();
                    boolean match = all || contains(ore(id), id, query);
                    var stack = BuiltInRegistries.ITEM.get(id).getDefaultInstance();
                    int tint = tints.computeIfAbsent(id, k -> mineralColor(stack, k));
                    add(entries, dots, id, ore(id), stack, tint, output.min() + output.max(), match);
                }
            } else {
                boolean all = query.isEmpty() || cell.products().stream().anyMatch(p -> contains(ore(p.item()), p.item(), query));
                add(entries, dots, cell.deposit(), name(cell), primary(cell), veinColor(cell.deposit()), 1,
                        all || matchesVein(cell, query));
            }
            if (dots.stream().anyMatch(ProspectorMap.Pigment::visible)) visibleCells.set(pigments.size() - 1);
        }
        if (data.projected()) {
            BitSet bodies = (BitSet) visibleCells.clone();
            visibleCells.clear();
            for (int i = 0; i < data.traces().size(); i++) {
                if (data.traces().get(i).parts().stream().anyMatch(p -> p.weight() > 0 && bodies.get(p.body()))) visibleCells.set(i);
            }
        }
        legend = entries.values().stream().sorted(Comparator.comparingInt(Legend::count).reversed()
                .thenComparing(entry -> entry.name.getString())).toList();
        scroll = Math.clamp(scroll, 0, maxScroll());
        if (selected >= 0 && !visibleCells.get(selected)) {
            selected = -1;
            status = Component.empty();
        }
        map.update(data, pigments, dark);
    }

    private void add(Map<ResourceLocation, Legend> rows, List<ProspectorMap.Pigment> dots,
            ResourceLocation id, Component name, ItemStack stack, int color, int weight, boolean match) {
        boolean first = dots.stream().noneMatch(part -> part.id().equals(id));
        if (first && match) {
            var previous = rows.get(id);
            rows.put(id, new Legend(id, name, stack, color, previous == null ? 1 : previous.count() + 1));
        }
        dots.add(new ProspectorMap.Pigment(id, color, weight, match && (filter == null || filter.equals(id))));
    }

    private static ItemStack primary(Cell cell) {
        if (cell.products().isEmpty()) return ItemStack.EMPTY;
        return BuiltInRegistries.ITEM.get(cell.products().getFirst().item()).getDefaultInstance();
    }

    private int veinColor(ResourceLocation id) {
        return veinColors.computeIfAbsent(id, k -> {
            float hue = (float) ((0.08 + veinColors.size() * 0.61803398875) % 1);
            return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(hue, 0.63F, 0.98F);
        });
    }

    // Sample the installed resource pack's sprite once per material. Colored dusts often share a tinted model.
    private int mineralColor(ItemStack stack, ResourceLocation key) {
        var client = Minecraft.getInstance();
        // Some resource optimizers discard the sprite's backing image after uploading its atlas.
        try {
            return sampleColor(stack, key, client);
        } catch (IllegalStateException | IllegalArgumentException unavailable) {
            return veinColor(key);
        }
    }

    private int sampleColor(ItemStack stack, ResourceLocation key, Minecraft client) {
        int tint = client.getItemColors().getColor(stack, 0);
        if (tint != -1 && (tint & 0xFFFFFF) != 0xFFFFFF) return tint | 0xFF000000;
        var sprite = client.getItemRenderer().getModel(stack, client.level, client.player, 0).getParticleIcon(ModelData.EMPTY).contents();
        var image = sprite.getOriginalImage();
        long red = 0, green = 0, blue = 0, total = 0;
        if (image != null) {
            int stride = Math.max(1, Math.max(sprite.width(), sprite.height()) / 24);
            for (int y = 0; y < sprite.height(); y += stride) {
                for (int x = 0; x < sprite.width(); x += stride) {
                    int pixel = image.getPixelRGBA(x, y);
                    if ((pixel >>> 24) < 128) continue;
                    int r = pixel & 255, g = pixel >>> 8 & 255, b = pixel >>> 16 & 255;
                    int max = Math.max(r, Math.max(g, b));
                    int weight = 1 + max - Math.min(r, Math.min(g, b));
                    red += (long) r * weight;
                    green += (long) g * weight;
                    blue += (long) b * weight;
                    total += weight;
                }
            }
        }
        if (total == 0) return veinColor(key);
        return 0xFF000000 | (int) (red / total) << 16 | (int) (green / total) << 8 | (int) (blue / total);
    }

    private int index(int x, int y) {
        x -= left + MAP;
        y -= top + MAP;
        if (x < 0 || y < 0 || x >= ProspectorMap.SPAN || y >= ProspectorMap.SPAN) return -1;
        if (data.projected()) return map.target(x, y);
        int index = ProspectorMap.cellAt(y, data.size()) * data.size() + ProspectorMap.cellAt(x, data.size());
        return visibleCells.get(index) ? index : -1;
    }

    private int maxScroll() { return Math.max(0, legend.size() - ROWS); }
    private int rowWidth() { return LIST_WIDTH - (maxScroll() > 0 ? 11 : 4); }
    private int thumb() { return Math.max(12, ROW_H * ROWS * ROWS / Math.max(ROWS, legend.size())); }
    private int travel() { return ROW_H * ROWS - thumb(); }
    private int thumbY() { return top + FIRST_ROW + travel() * scroll / Math.max(1, maxScroll()); }

    private int row(int x, int y) {
        int start = left + LIST + 2;
        if (x < start || x >= start + rowWidth() || y < top + FIRST_ROW || y >= top + FIRST_ROW + ROW_H * ROWS) return -1;
        int index = scroll + (y - top - FIRST_ROW) / ROW_H;
        return index < legend.size() ? index : -1;
    }

    private void guide() {
        if (selected < 0) return;
        var cell = data.target(selected);
        if (target != null && target.dimension.equals(data.dimension()) && target.pos.equals(cell.point())) {
            target = null;
            status = text("scan_stopped");
            return;
        }
        String label = name(cell).getString();
        target = new Target(data.dimension(), cell.point(), label);
        int count = ProspectorWaypoints.add(minecraft.level.dimension(), cell.point(), label, veinColor(cell.deposit()));
        status = count > 0 ? text("scan_maps", count) : text("scan_guiding");
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = (int) mouseX, y = (int) mouseY;
        if (button == 0 && maxScroll() > 0 && x >= left + LIST + LIST_WIDTH - 8 && x < left + LIST + LIST_WIDTH
                && y >= top + FIRST_ROW && y < top + FIRST_ROW + ROW_H * ROWS) {
            draggingBar = true;
            grabOffset = y >= thumbY() && y < thumbY() + thumb() ? y - thumbY() : thumb() / 2;
            dragBar(y);
            return true;
        }
        if (x >= left + LIST && x < left + LIST + LIST_WIDTH && y >= top + 6 && y < top + 24) {
            if (button == 1 || x >= left + LIST + LIST_WIDTH - 14) search.setValue("");
            setFocused(search);
            search.mouseClicked(mouseX, mouseY, button);
            return true;
        }
        int cell = index(x, y);
        if (cell >= 0 && (button == 0 || button == 1)) {
            selected = cell;
            setFocused(null);
            status = Component.empty();
            if (button == 1) guide();
            return true;
        }
        if (button == 0 && x >= left + MAP && x < left + MAP + ProspectorMap.SPAN
                && y >= top + MAP && y < top + MAP + ProspectorMap.SPAN) {
            selected = -1;
            status = Component.empty();
            setFocused(null);
            return true;
        }
        int item = row(x, y);
        if (item >= 0 && (button == 0 || button == 1)) {
            var id = legend.get(item).id;
            filter = button == 1 || id.equals(filter) ? null : id;
            setFocused(null);
            rebuildList();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void dragBar(double mouseY) {
        scroll = Math.clamp((int) Math.round((mouseY - grabOffset - top - FIRST_ROW) * maxScroll() / Math.max(1, travel())),
                0, maxScroll());
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (draggingBar && button == 0) {
            dragBar(y);
            return true;
        }
        return super.mouseDragged(x, y, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        draggingBar = false;
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        int point = index((int) x, (int) y);
        if (point >= 0 && vertical != 0) {
            int limit = detailRows();
            int size = details(data.target(point)).size();
            if (size > limit) {
                focusDetail(point);
                detailOffset = Math.clamp(detailOffset - (int) Math.signum(vertical) * 3, 0, size - limit + 1);
                return true;
            }
        }
        if (x >= left + LIST && x < left + LIST + LIST_WIDTH && y >= top + FIRST_ROW && y < top + FIRST_ROW + ROWS * ROW_H) {
            int steps = (int) (Math.signum(vertical) * Math.max(1, Math.abs(vertical)));
            scroll = Math.clamp((long) scroll - steps, 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(x, y, horizontal, vertical);
    }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float partial) {
        super.renderBackground(g, x, y, partial);
        GuiUtils.renderBackgroundTexture(g, GuiMekanism.BASE_BACKGROUND, 4, 4, left, top, WIDTH, HEIGHT, 256, 256);
        if (left >= 26) {
            for (int y0 = 6; y0 <= (VeinSources.MKE.equals(data.source()) ? 62 : 34); y0 += 28) {
                GuiUtils.blitNineSlicedSized(g, HOLDER, left - 26, top + y0, 26, 26, 4, 26, 9, 0, 0, 26, 9);
            }
        }
        inner(g, left + 5, top + 5, ProspectorMap.SPAN + 5, ProspectorMap.SPAN + 5);
        map.draw(g, left + MAP, top + MAP);
        int hover = index(x, y);
        if (data.projected()) {
            g.enableScissor(left + MAP, top + MAP, left + MAP + ProspectorMap.SPAN, top + MAP + ProspectorMap.SPAN);
            if (hover >= 0 && hover != selected) marker(g, hover, 0xFFFFFFFF);
            if (selected >= 0) marker(g, selected, 0xFFFFD94D);
            g.disableScissor();
        } else {
            drawRegions(g, hover);
        }
        drawPlayer(g);
        drawList(g, x, y);
        var choice = selected < 0 ? null : data.target(selected);
        waypoint.active = choice != null;
        bind.active = choice != null && !data.strict() && (!data.projected() || data.complete() && choice.remaining() != 0);
        Component line = status;
        if (line.getString().isEmpty() && data.projected() && !data.complete()) line = text("scanning");
        else if (line.getString().isEmpty() && choice != null) {
            line = name(choice).copy().append("   " + choice.point().getX() + ", " + choice.point().getZ() + "   ")
                    .append(distance(minecraft.player.blockPosition(), choice.point()));
        }
        if (!line.getString().isEmpty()) {
            int w = Math.min(WIDTH, font.width(line) + 12);
            int x0 = left + (WIDTH - w) / 2, y0 = top + HEIGHT + 2;
            inner(g, x0, y0, w, 15);
            g.drawString(font, font.plainSubstrByWidth(line.getString(), w - 10), x0 + 5, y0 + 4, SpecialColors.TEXT_SCREEN.argb(), false);
        }
    }

    private void marker(GuiGraphics g, int target, int color) {
        int pixel = data.traces().get(target).pixel();
        int x = left + MAP + pixel % ProspectorMap.SPAN, y = top + MAP + pixel / ProspectorMap.SPAN;
        for (int i : SIGNS) {
            for (int j : SIGNS) {
                g.fill(x + i * 5, y + j * 5, x + i * 2, y + j * 5 + 1, color);
                g.fill(x + i * 5, y + j * 5, x + i * 5 + 1, y + j * 2, color);
            }
        }
    }

    private void drawRegions(GuiGraphics g, int hover) {
        for (int i = 0; i < data.cells().size(); i++) {
            int side = data.size();
            int x0 = left + MAP + ProspectorMap.edge(i % side, side);
            int y0 = top + MAP + ProspectorMap.edge(i / side, side);
            int x1 = left + MAP + ProspectorMap.edge(i % side + 1, side);
            int y1 = top + MAP + ProspectorMap.edge(i / side + 1, side);
            var cell = data.cells().get(i);
            if (cell.grade() > 100 && visibleCells.get(i)) {
                g.fill(x1 - 4, y0 + 1, x1, y0 + 3, 0xFFFFD44C);
                g.fill(x1 - 2, y0 + 3, x1, y0 + 5, 0xFFFFD44C);
            }
            if (i == selected || i == hover) {
                g.renderOutline(x0, y0, x1 - x0 + 1, y1 - y0 + 1, i == selected ? 0xFFFFD84D : 0xFFFFFFFF);
            }
        }
    }

    private void drawList(GuiGraphics g, int x, int y) {
        int x0 = left + LIST;
        inner(g, x0, top + 5, LIST_WIDTH, 20);
        if (!search.getValue().isEmpty()) {
            g.drawString(font, "×", x0 + LIST_WIDTH - 11, top + 11, 0xFFEEEEEE, false);
        }
        inner(g, x0, top + FIRST_ROW - 2, LIST_WIDTH, ROW_H * ROWS + 5);
        int w = rowWidth();
        for (int i = 0; i < ROWS && i + scroll < legend.size(); i++) {
            var entry = legend.get(i + scroll);
            int y0 = top + FIRST_ROW + i * ROW_H;
            boolean active = entry.id.equals(filter);
            boolean hovered = row(x, y) == i + scroll;
            if (active || hovered) {
                g.fill(x0 + 2, y0, x0 + w + 2, y0 + ROW_H, active ? 0x7741B484 : 0x4082DDD0);
                if (active) g.renderOutline(x0 + 2, y0, w, ROW_H, SpecialColors.TEXT_SCREEN.argb());
            } else if ((i & 1) == 0) g.fill(x0 + 2, y0, x0 + w + 2, y0 + ROW_H, 0x14FFFFFF);
            g.fill(x0 + 5, y0 + 3, x0 + 8, y0 + 15, ProspectorMap.contrast(entry.color, dark));
            g.pose().pushPose();
            g.pose().translate(x0 + 10, y0 + 3, 0);
            g.pose().scale(0.75F, 0.75F, 1);
            g.renderItem(entry.icon, 0, 0);
            g.pose().popPose();
            String qty = Integer.toString(entry.count);
            int end = x0 + w - 3 - font.width(qty);
            g.drawString(font, qty, end, y0 + 5, SpecialColors.TEXT_SCREEN.argb(), false);
            drawName(g, entry.name, x0 + 25, end - 3, y0, active || hovered, active || hovered ? 0xFFFFFFFF : 0xFFE2ECE9);
        }
        if (maxScroll() > 0) {
            int barLeft = x0 + LIST_WIDTH - 8;
            g.fill(barLeft, top + FIRST_ROW, barLeft + 6, top + FIRST_ROW + ROW_H * ROWS, 0xFF414243);
            drawButton(g, barLeft, thumbY(), 6, thumb(), true, draggingBar);
        }
        if (legend.isEmpty() && (!data.projected() || data.complete())) {
            g.drawCenteredString(font, text(data.complete() ? "scan_empty" : "scanning"),
                    x0 + LIST_WIDTH / 2, top + 94, 0xFFEFEFEF);
        }
    }

    private void drawName(GuiGraphics g, Component name, int from, int to, int y, boolean scrollText, int color) {
        if (font.width(name) <= to - from) {
            g.drawString(font, name, from, y + 5, color, false);
        } else if (scrollText) {
            net.minecraft.client.gui.components.AbstractWidget.renderScrollingString(g, font, name, from, y, to, y + ROW_H, color);
        } else {
            g.drawString(font, font.plainSubstrByWidth(name.getString(), to - from - font.width("…")) + "…", from, y + 5, color, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
        super.render(g, x, y, partial);
        int hover = index(x, y);
        focusDetail(hover);
        if (hover >= 0 && !draggingBar) {
            var rows = details(data.target(hover));
            int limit = detailRows();
            if (rows.size() > limit) {
                int count = limit - 3;
                detailOffset = Math.min(detailOffset, rows.size() - 2 - count);
                var page = new ArrayList<>(rows.subList(0, 2));
                page.addAll(rows.subList(2 + detailOffset, 2 + detailOffset + count));
                page.add(text("scan_scroll", detailOffset + 1, detailOffset + count, rows.size() - 2).withStyle(ChatFormatting.YELLOW));
                rows = page;
            }
            g.renderComponentTooltip(font, rows, x, y);
        } else if (row(x, y) >= 0 && !draggingBar) {
            var entry = legend.get(row(x, y));
            g.renderComponentTooltip(font, List.of(entry.name, text(data.projected() ? "scan_bodies" : "scan_rows", entry.count()).withStyle(ChatFormatting.GRAY)), x, y);
        }
    }

    private static void inner(GuiGraphics g, int x, int y, int w, int h) {
        int edge = GuiInnerScreen.SCREEN_SIZE;
        GuiUtils.renderBackgroundTexture(g, GuiInnerScreen.SCREEN, edge, edge, x, y, w, h, 256, 256);
    }

    private static void drawButton(GuiGraphics g, int x, int y, int w, int h, boolean enabled, boolean hover) {
        int row = !enabled ? 0 : hover ? 2 : 1;
        GuiUtils.blitNineSlicedSized(g, GuiElement.ButtonBackground.DEFAULT.getTexture(), x, y, w, h,
                20, 4, 200, 20, 0, row * 20, 200, 60);
    }

    private static void glyph(GuiGraphics g, int x, int y, Icon icon, int ink) {
        switch (icon) {
            case SUN -> {
                g.fill(x + 3, y + 3, x + 9, y + 9, 0xFF915813);
                g.fill(x + 4, y + 4, x + 8, y + 8, 0xFFFFDB48);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    int dx = (int) Math.round(Math.sin(a) * 5), dy = (int) Math.round(Math.cos(a) * 5);
                    g.fill(x + 5 + dx, y + 5 + dy, x + 7 + dx, y + 7 + dy, 0xFFBB7918);
                }
            }
            case BASE, SPECIAL -> {
                for (int i = 0; i < 3; i++) {
                    boolean active = i == (icon == Icon.BASE ? 2 : 0);
                    g.fill(x + 1, y + i * 4, x + 11, y + 3 + i * 4, active ? 0xFF51F6B7 : 0xFF323439);
                    g.fill(x + 2, y + i * 4, x + 10, y + 2 + i * 4, active ? 0xFF86FFCA : 0xFFAFB6BA);
                }
            }
            case REFRESH -> {
                g.fill(x + 2, y + 2, x + 9, y + 4, ink);
                g.fill(x + 1, y + 3, x + 3, y + 9, ink);
                g.fill(x + 2, y + 8, x + 9, y + 10, ink);
                g.fill(x + 8, y + 7, x + 10, y + 9, ink);
                for (int i = 0; i < 4; i++) g.fill(x + 7 + i, y + i, x + 8 + i, y + 7 - i, ink);
            }
            case SOURCE, LIST, GUIDE, LINK -> {
                int base = switch (icon) {
                    case SOURCE -> 0xFF58FFD4;
                    case LIST -> 0xFFFFCF78;
                    case GUIDE -> 0xFFFF7D69;
                    default -> 0xFF70CEFF;
                };
                if (icon == Icon.LIST) {
                    for (int i = 2; i < 12; i += 4) g.fill(x + 1, y + i - 1, x + 11, y + i + 1, base);
                } else if (icon == Icon.SOURCE) {
                    g.renderOutline(x + 1, y + 1, 8, 8, base);
                    g.fill(x + 4, y + 4, x + 6, y + 6, base);
                    g.fill(x + 8, y + 8, x + 11, y + 11, base);
                } else if (icon == Icon.GUIDE) {
                    for (int i = 0; i < 5; i++) g.fill(x + 2 + i, y + 2, x + 10 - i, y + 4 + i * 2, ink == SpecialColors.TEXT_INACTIVE_BUTTON.argb() ? ink : base);
                } else {
                    int color = ink == SpecialColors.TEXT_INACTIVE_BUTTON.argb() ? ink : base;
                    g.renderOutline(x + 1, y + 1, 6, 6, color);
                    g.renderOutline(x + 5, y + 5, 6, 6, color);
                    g.fill(x + 4, y + 4, x + 8, y + 8, color);
                }
            }
        }
    }

    private void drawPlayer(GuiGraphics g) {
        var player = minecraft.player;
        int blocks = data.width();
        double scale = ProspectorMap.SPAN / (double) (blocks * data.size());
        int x = left + MAP + (int) ((player.getX() - (Math.floorDiv(data.origin().getX(), blocks) - data.size()/2) * blocks) * scale);
        int y = top + MAP + (int) ((player.getZ() - (Math.floorDiv(data.origin().getZ(), blocks) - data.size()/2) * blocks) * scale);
        g.pose().pushPose();
        g.pose().translate(x, y, 210);
        g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(player.getYRot()));
        for (int i = 0; i < 10; i++) {
            int radius = (10 - i) / 2;
            g.fill(-radius - 1, i - 6, radius + 2, i - 3, 0xFF2A1010);
        }
        for (int i = 0; i < 10; i++) {
            int radius = (10 - i) / 2;
            g.fill(-radius, i - 5, radius + 1, i - 4, 0xFFFF3026);
        }
        g.pose().popPose();
    }

    private void focusDetail(int hover) {
        if (hover != detailPoint) {
            detailPoint = hover;
            detailOffset = 0;
        }
    }

    private int detailRows() {
        return Math.max(5, (height - 36) / (font.lineHeight + 1));
    }

    private List<Component> details(Cell c) {
        var lines = new ArrayList<Component>();
        lines.add(name(c).copy().withStyle(ChatFormatting.AQUA));
        lines.add(distance(minecraft.player.blockPosition(), c.point()).copy().append(" · " + c.point().getX() + ", " + c.point().getZ()));
        if (data.basic()) lines.add(text("base").withStyle(ChatFormatting.GREEN));
        else if (c.grade() > 0) lines.add(text("grade", c.grade()).withStyle(ChatFormatting.GOLD));
        if (!c.shares().isEmpty()) MineralShare.describe(lines, c.shares(), true);
        else if (c.remaining() >= 0) lines.add(text(data.source().equals(VeinSources.MKE) ? "rich" : "remaining", c.remaining()));
        var query = search.getValue().strip().toLowerCase(Locale.ROOT);
        boolean all = !products || query.isEmpty() || matchesVein(c, query);
        for (var p : c.products()) {
            if (products && filter != null && !filter.equals(p.item())) continue;
            if (!all && !contains(ore(p.item()), p.item(), query)) continue;
            Component label = ore(p.item());
            if (p.associate()) label = text("companion", label);
            if (data.source().equals(VeinSources.MKE)) {
                label = text("entry", label, p.min() == p.max() ? Integer.toString(p.min()) : p.min() + "–" + p.max());
                if (p.sample()) label = text("requires", label, ore(p.item()));
            }
            lines.add(label.copy().withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }
}
