package dev.mekenthalpy.client;

import dev.mekenthalpy.item.EnthalpyItems;
import dev.mekenthalpy.miner.MineralShare;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.MinerView;
import dev.mekenthalpy.miner.VeinSources;
import dev.mekenthalpy.miner.VirtualMining;
import dev.mekenthalpy.miner.VirtualMining.Action;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import mekanism.client.SpecialColors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.element.GuiDigitalSwitch;
import mekanism.client.gui.element.GuiElement;
import mekanism.client.gui.element.GuiInsetElement;
import mekanism.client.gui.element.button.DigitalButton;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.tooltip.TooltipUtils;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.MekanismLang;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import static dev.mekenthalpy.miner.VirtualMining.text;

/** Controls fitted to the native Digital Miner and its existing 85 x 140 filter screen. */
public final class VeinControls {
    private VeinControls() {}

    private static void send(int menu, Action action) {
        PacketDistributor.sendToServer(new VirtualMining.Command(menu, action.ordinal()));
    }

    private static String factor(double value) {
        return BigDecimal.valueOf(value).setScale(8, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    // Only explain a known condition. The server's socket mask is authoritative, including pack restrictions.
    static String standbyHint(TileEntityDigitalMiner tile, ItemStack part, String fallback) {
        var view = MinerBridge.of(tile).client();
        if (part.is(EnthalpyItems.BULK_EJECTION_AUGMENT.get()) && !tile.getDoEject()) return "miner.mekenthalpy.wait_eject";
        if (part.is(EnthalpyItems.MINING_FORTUNE_AUGMENT.get())) {
            if (view.virtual()) return "miner.mekenthalpy.wait_physical";
            if (view.silkApplied()) return "miner.mekenthalpy.wait_no_silk";
        }
        boolean parallel = part.is(EnthalpyItems.PARALLEL_MINING_AUGMENT.get());
        boolean conserve = part.is(EnthalpyItems.VEIN_CONSERVATION_AUGMENT.get());
        boolean remote = part.is(EnthalpyItems.REMOTE_EFFICIENCY_AUGMENT.get());
        boolean silk = part.is(EnthalpyItems.SILK_EFFICIENCY_AUGMENT.get());
        if (parallel || conserve || remote) {
            if (!view.enabled() || remote && !view.remote()) return "miner.mekenthalpy.wait_resonator";
            if (!view.virtual()) return "miner.mekenthalpy.wait_vein";
        }
        if (view.external() && (parallel || conserve || silk)) return "miner.mekenthalpy.wait_native";
        if (silk && !view.silkApplied()) return "miner.mekenthalpy.wait_silk";
        if (silk && view.effectiveSilk() == 1) return "miner.mekenthalpy.silk_floor";
        if (conserve && view.basic()) return "miner.mekenthalpy.wait_special";
        if (conserve && view.effects().conservation() > 0 && view.balance() == 0) return "miner.mekenthalpy.wait_rich";
        if (view.virtual() && view.paid() > 0 && (parallel || remote || conserve || silk)) {
            return "miner.mekenthalpy.wait_job";
        }
        if (parallel && view.virtual() && view.energy() > 0) return "miner.mekenthalpy.wait_parallel";
        return fallback;
    }

    static void addActiveEffect(List<Component> lines, TileEntityDigitalMiner tile, ItemStack part) {
        var view = MinerBridge.of(tile).client();
        var effects = view.effects();
        if (part.is(EnthalpyItems.MINING_FORTUNE_AUGMENT.get())) {
            lines.add(text("fortune_level", effects.fortune()).withStyle(ChatFormatting.AQUA));
        } else if (part.is(EnthalpyItems.SILK_EFFICIENCY_AUGMENT.get())) {
            lines.add(text("silk_cost", factor(view.effectiveSilk())).withStyle(ChatFormatting.AQUA));
        } else if (part.is(EnthalpyItems.REMOTE_EFFICIENCY_AUGMENT.get())) {
            lines.add(text("remote_factor", factor(effects.remoteCost())).withStyle(ChatFormatting.AQUA));
        } else if (part.is(EnthalpyItems.VEIN_CONSERVATION_AUGMENT.get())) {
            lines.add(text("conservation", effects.conservation(), effects.credit()).withStyle(ChatFormatting.AQUA));
        } else if (part.is(EnthalpyItems.PARALLEL_MINING_AUGMENT.get())) {
            lines.add(text("parallel_cycle", effects.batches()).withStyle(ChatFormatting.AQUA));
        }
    }

    private static List<Component> details(MinerView v) {
        List<Component> lines = new ArrayList<>();
        var effects = v.effects();
        if (!v.virtual()) {
            lines.add(text("physical").withStyle(ChatFormatting.AQUA));
            if (effects.fortune() > 0) lines.add(text("fortune_level", effects.fortune()));
            if (v.silkApplied()) lines.add(text("silk_cost", factor(v.effectiveSilk())));
            lines.add(MekanismLang.NEEDED_PER_TICK.translate(EnergyDisplay.of(v.perTick())));
            return lines;
        }
        if (v.outsideRange()) lines.add(text("local_distance").withStyle(ChatFormatting.RED));
        else lines.add(text(v.remote() ? "remote" : "local").append(" · ").append(v.deposit()).withStyle(ChatFormatting.AQUA));
        lines.add(text(v.source().bound() ? "fixed_source" : "source", v.source().title()).withStyle(ChatFormatting.GRAY));
        if (!v.target().isEmpty()) {
            var address = v.target().split(" · ", 2);
            var line = address.length == 2 ? VeinSources.location(address[0], address[1]) : Component.literal(v.target());
            lines.add(line.withStyle(ChatFormatting.GRAY));
        }
        if (v.source().bound() && !v.remote()) {
            lines.add(v.rangeDetails().copy().withStyle(v.outsideRange() ? ChatFormatting.GOLD : ChatFormatting.GRAY));
        }
        if (v.outsideRange()) return lines;
        if (v.source().bound()) lines.add(text("source_locked").withStyle(ChatFormatting.DARK_GRAY));
        boolean mixed = v.source().minerals().size() > 1;
        if (!v.name().isEmpty()) {
            if (v.source().grade() > 0) lines.add(text("grade", v.source().grade()).withStyle(ChatFormatting.GOLD));
            lines.add(v.stock());
            if (mixed) {
                lines.add(text("mixed").withStyle(ChatFormatting.GOLD));
                MineralShare.describe(lines, v.source().minerals(), true);
            }
            if (!v.external() && !v.basic()) lines.add(text("rich_note").withStyle(ChatFormatting.GRAY));
        }
        if ("locked_job".equals(v.status())) lines.add(text("resume_required").withStyle(ChatFormatting.YELLOW));
        if (v.energy() != 0) {
            if (effects.batches() > 1) lines.add(text("parallel_cycle", effects.batches()).withStyle(ChatFormatting.AQUA));
            lines.add(text(v.ie() ? "fee_bucket" : effects.batches() > 1 ? "fee_cycle" : "fee", EnergyDisplay.of(v.energy()).getTextComponent(),
                    EnergyDisplay.of(v.perTick()).getTextComponent(), v.ticks()));
            lines.add(text("progress", EnergyDisplay.of(v.paid()).getTextComponent(), EnergyDisplay.of(v.energy()).getTextComponent()));
        }
        if (v.remote() && v.energy() != 0) lines.add(text("remote_factor", factor(effects.remoteCost())));
        if (v.silkApplied()) lines.add(text("silk_cost", factor(v.effectiveSilk())));
        if (effects.conservation() > 0) lines.add(text("conservation", effects.conservation(), effects.credit()));
        if (v.pendingSilk()) lines.add(text("silk_next").withStyle(ChatFormatting.YELLOW));
        if (v.ie()) lines.add(text("whole_bucket"));
        if (mixed) return lines;
        if (!v.entries().isEmpty() && !v.external()) lines.add(text("normal_yield").withStyle(ChatFormatting.GRAY));
        int first = Math.max(0, v.selected() - 1) / 8 * 8;
        for (int i = first; i < Math.min(first + 8, v.entries().size()); i++) lines.add(v.entries().get(i).display());
        if (v.entries().size() > 8) lines.add(text(v.external() ? "more_ie" : "more", v.entries().size()));
        return lines;
    }

    /** Use only the text area for hover. Positioning a long tooltip against the entire MEK screen
     * can move its first lines above the window when the GUI scale is high. */
    public static GuiElement info(GuiMekanism<?> gui, Supplier<MinerView> state, boolean config) {
        return new GuiElement(gui, config ? 9 : 7, config ? 36 : 19, config ? 85 : 77, config ? 34 : 36) {
            @Override
            public boolean isMouseOver(double x, double y) {
                if (!super.isMouseOver(x, y)) return false;
                var v = state.get();
                if (!v.virtual() && v.effects().fortune() == 0 && !(v.silkApplied() && v.effects().silkCost() < 1)) return false;
                return config || v.virtual() || x < getGuiLeft() + 64 || y >= getGuiTop() + 39;
            }

            @Override
            public boolean isValidClickButton(int button) {
                return false;
            }

            @Override
            public void renderToolTip(GuiGraphics graphics, int x, int y) {
                graphics.renderComponentTooltip(font(), details(state.get()), x, y);
            }
        };
    }

    /** The tab changes mode; MEK's own Config and Back buttons continue to open the two native menus. */
    public static GuiInsetElement<TileEntityDigitalMiner> tab(GuiMekanism<?> gui, MekanismTileContainer<TileEntityDigitalMiner> menu, int y) {
        var tab = new AdaptiveMachineTab<>(gui, menu.getTileEntity(), y) {
            private final ItemStack local = EnthalpyItems.VEIN_RESONATOR.toStack();
            private final ItemStack remote = EnthalpyItems.REMOTE_VEIN_RESONATOR.toStack();

            @Override
            public void tick() {
                var v = MinerBridge.of(dataSource).client();
                visible = v.enabled() || v.virtual();
                super.tick();
            }

            @Override
            public void onClick(double mouseX, double mouseY, int button) {
                send(menu.containerId, Action.MODE);
            }

            @Override
            public void updateTooltip(int x, int y) {
                var v = MinerBridge.of(dataSource).client();
                var action = v.running() ? "stop_first" : v.paid() > 0 ? "locked_job" : v.virtual() ? "to_physical" : "to_virtual";
                setTooltip(TooltipUtils.create(List.of(text(v.virtual() ? "virtual" : "physical").withStyle(ChatFormatting.AQUA),
                        text(action), text("config_hint").withStyle(ChatFormatting.GRAY))));
            }

            @Override
            protected void colorTab(GuiGraphics graphics) {
                MekanismRenderer.color(graphics, SpecialColors.TAB_UPGRADE);
            }

            @Override
            protected void drawBackgroundOverlay(GuiGraphics graphics) {
                gui.renderItem(graphics, MinerBridge.of(dataSource).client().remote() ? remote : local, getButtonX() + 1, getButtonY() + 1);
            }

            @Override
            protected void drawButtonText(GuiGraphics graphics, int mouseX, int mouseY) {}
        };
        tab.setMessage(text("title"));
        tab.visible = false;
        return tab;
    }

    /** Keep the original switch spacing and hit boxes. Inactive controls retain a reason on hover. */
    public static GuiElement unavailable(GuiDigitalSwitch original, Supplier<MinerView> state, boolean pull) {
        var mask = new GuiElement(original.gui(), original.getRelativeX(), original.getRelativeY(),
                original.getWidth(), original.getHeight()) {
            @Override
            public void tick() {
                var v = state.get();
                visible = v.virtual() && (pull || !v.silkAvailable());
                original.active = !visible;
            }

            @Override
            public void updateTooltip(int x, int y) {
                setTooltip(Tooltip.create(text(pull ? "no_pull" : state.get().external() ? "silk_ie" : "silk_none")));
            }

            @Override
            public boolean isValidClickButton(int button) {
                return false;
            }

            @Override
            public void renderForeground(GuiGraphics graphics, int mouseX, int mouseY) {
                graphics.fill(relativeX, relativeY, getRelativeRight(), relativeY + 27, 0xB01B1B1B);
            }
        };
        mask.tick();
        return mask;
    }

    public static Tooltip silkHint(MinerView view) {
        return TooltipUtils.create(List.of(MekanismLang.MINER_SILK.translate(), text("silk_price", factor(view.effectiveSilk())),
                text("silk_next").withStyle(ChatFormatting.GRAY)));
    }

    public static DigitalButton choice(GuiMekanism<?> gui, int menu, Supplier<MinerView> state, int y, Action action) {
        var button = new DigitalButton(gui, 14, y, 75, 17, () -> "miner.mekenthalpy.title", (element, mx, my) -> {
            send(menu, action);
            return true;
        }) {
            @Override
            public void tick() {
                super.tick();
                var v = state.get();
                boolean edit = v.enabled() && !v.running() && v.paid() == 0 && !v.outsideRange();
                visible = switch (action) {
                    case SOURCE -> v.source().switchable() && !v.remote();
                    case READ_CORE -> v.ie() && v.source().needsCore() && !v.remote() && !v.source().bound();
                    case CALIBRATE -> needsCalibration(v);
                    default -> !v.external();
                };
                active = edit && (action != Action.SELECT || !v.entries().isEmpty());
                if (!visible) return;
                setMessage(switch (action) {
                    case SOURCE -> text("source", v.source().title());
                    case LAYER -> text(v.basic() ? "base" : "special");
                    case READ_CORE -> text("read_core");
                    case CALIBRATE -> text("sample");
                    case SELECT -> v.selected() == 0 || v.selected() > v.entries().size() ? text("filters")
                            : BuiltInRegistries.ITEM.get(v.entries().get(v.selected() - 1).item()).getDescription();
                    default -> Component.empty();
                });
            }

            @Override
            public void updateTooltip(int x, int y) {
                var hint = switch (action) {
                    case SOURCE -> "switch_source";
                    case LAYER -> "layer_hint";
                    case READ_CORE -> "core";
                    case CALIBRATE -> "need_sample";
                    default -> "filter_hint";
                };
                var lines = new ArrayList<Component>();
                lines.add(text(hint));
                if (action == Action.SOURCE) {
                    var v = state.get();
                    if (v.ie()) lines.add(text(v.source().needsCore() ? "strict_hint" : v.source().regional()
                            ? "area_hint" : "exact_hint").withStyle(ChatFormatting.GRAY));
                    if (!active) lines.add(text(v.paid() > 0 ? "locked_job" : "stop_first").withStyle(ChatFormatting.YELLOW));
                }
                if (action == Action.CALIBRATE || action == Action.SELECT) {
                    var v = state.get();
                    v.entries().stream().filter(e -> action == Action.SELECT || e.included() && e.locked())
                            .limit(8).forEach(e -> lines.add(e.display()));
                }
                setTooltip(TooltipUtils.create(lines));
            }
        };
        button.tick();
        return button;
    }

    // Show only collected products. A single selected product can be beyond the first four entries.
    private static List<MinerView.Entry> previewItems(MinerView v) {
        return v.entries().stream().filter(MinerView.Entry::included).limit(4).toList();
    }

    public static GuiSlot preview(GuiMekanism<?> gui, Supplier<MinerView> state, int index) {
        var slot = new GuiSlot(SlotType.DIGITAL, gui, 15 + 18 * index, 135) {
            private MinerView previous;
            private MinerView.Entry current;

            @Override
            public void tick() {
                super.tick();
                var v = state.get();
                if (previous == v) return;
                previous = v;
                var items = previewItems(v);
                visible = index < items.size() && !needsCalibration(v);
                current = visible ? items.get(index) : null;
                if (visible) move(15 + (4 - items.size()) * 9 + 18 * index - relativeX, 0);
            }

            @Override
            protected void drawContents(GuiGraphics graphics) {
                if (current != null) {
                    gui().renderItem(graphics, new ItemStack(BuiltInRegistries.ITEM.get(current.item()), current.count()),
                            getRelativeX() + 1, getRelativeY() + 1);
                }
            }

            @Override
            public void updateTooltip(int x, int y) {
                if (current != null) setTooltip(TooltipUtils.create(List.of(current.display(),
                        text(state.get().ie() ? "whole_bucket" : "normal_yield"))));
            }
        };
        slot.setRenderAboveSlots().setRenderHover(true);
        slot.tick();
        return slot;
    }

    private static boolean needsCalibration(MinerView v) {
        return !v.external() && v.entries().stream().anyMatch(e -> e.included() && e.locked());
    }
}
