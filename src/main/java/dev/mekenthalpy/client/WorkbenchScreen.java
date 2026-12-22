package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.menu.WorkbenchMenu;
import dev.mekenthalpy.miner.ProspectorItem;
import dev.mekenthalpy.miner.VirtualMining;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.client.gui.GuiConfigurableTile;
import mekanism.client.gui.element.GuiInnerScreen;
import mekanism.client.gui.element.bar.GuiVerticalPowerBar;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.gauge.GaugeType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.element.tab.GuiEnergyTab;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class WorkbenchScreen extends GuiConfigurableTile<WorkbenchTile, MekanismTileContainer<WorkbenchTile>> {
    private final List<GuiSlot> sockets = new ArrayList<>();
    private MekanismButton refill;
    private FluidTankGauge repairTank;

    public WorkbenchScreen(MekanismTileContainer<WorkbenchTile> menu, Inventory owner, Component title) {
        super(menu, owner, title);
        dynamicSlots = true;
        if (tile.tinker()) {
            imageHeight += WorkbenchMenu.EXTRA_HEIGHT;
            inventoryLabelY = imageHeight - 92;
        }
    }

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(WorkbenchBlocks.MENU.get(), WorkbenchScreen::new);
    }

    @Override
    protected void addGuiElements() {
        super.addGuiElements();
        addRenderableWidget(new GuiEnergyTab(this, tile.energy(), tile::energyUsed));
        addRenderableWidget(new GuiVerticalPowerBar(this, tile.energy(), 164, 15));
        if (!tile.tinker()) {
            repairTank = new FluidTankGauge(tile::fluid, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 140, 18);
            repairTank.visible = tile.service() == 1 || !tile.fluid().isEmpty();
            addRenderableWidget(repairTank);
            return;
        }
        addRenderableWidget(new FluidTankGauge(tile::fluid, () -> tile.getFluidTanks(null), GaugeType.SMALL_MED, this, 140, 18));
        addRenderableWidget(new GuiInnerScreen(this, 35, 16, 99, 52, this::summary)
                .tooltip(() -> List.of(label("tool_hint"), label("shift_hint"), label("stage_hint"))));
        refill = addRenderableWidget(new MekanismButton(this, 94, 74, 74, 16, Component.empty(),
                (button, mx, my) -> { send(WorkbenchMenu.MODE); return true; }));
        refill.setTooltip(Tooltip.create(label("toggle_refill")));
        sockets.clear();
        sockets.add(addRenderableWidget(socket(-1, 10, 73, SlotType.EXTRA)));
        for (int i = 0; i < MachineUpgrades.AUGMENT_SLOT_COUNT; i++) {
            sockets.add(addRenderableWidget(socket(i, 7 + 18 * i, 95,
                    i == MachineUpgrades.EJECTION_SOCKET ? SlotType.OUTPUT : SlotType.NORMAL)));
        }
        updateSockets();
    }

    private WorkbenchMenu bench() {
        return (WorkbenchMenu) getMenu();
    }

    private List<Component> summary() {
        var target = tile.workpiece();
        if (target.isEmpty()) return List.of(label("tool_hint"), label("shift_hint"));
        var fitted = tile.installedPart(-1);
        var lines = new ArrayList<Component>();
        lines.add(target.getHoverName().copy().withStyle(ChatFormatting.AQUA));
        if (!bench().socketVisible(-1) && bench().socketCount() == 0) {
            lines.add(label("unsupported").copy().withStyle(ChatFormatting.GRAY));
            return lines;
        }
        if (bench().socketVisible(-1)) {
            lines.add(fitted.isEmpty() ? Component.translatable("menu.mekenthalpy.component_empty") : fitted.getHoverName());
        }
        if (target.getItem() instanceof ProspectorItem) lines.add(VirtualMining.text("scan_size", ProspectorItem.diameter(target)));
        else {
            int size = bench().socketCount();
            int used = 0;
            for (int i = 0; i < MachineUpgrades.AUGMENT_SLOT_COUNT; i++) {
                if (bench().socketVisible(i) && !tile.installedPart(i).isEmpty()) used++;
            }
            if (size > 0) lines.add(label("occupied", used, size));
        }
        return lines;
    }

    private void send(int action) {
        if (currentlyQuickCrafting() || minecraft == null || minecraft.gameMode == null) return;
        ((MachineAugmentWindow.SocketClickState) (Object) this).mekenthalpy$consumeSocketClick();
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    private GuiSlot socket(int index, int x, int y, SlotType type) {
        return new GuiSlot(type, this, x, y) {
            @Override
            public boolean mouseClicked(double mx, double my, int button) {
                // GuiSlot deliberately stays inactive as a widget. Its inset bounds handle both buttons.
                int edge = borderSize();
                if (!visible || mx < getX() + edge || mx >= getRight() - edge || my < getY() + edge || my >= getBottom() - edge
                        || !checkWindows(mx, my)) return false;
                if (button == 1 && index >= 0 && menu.getCarried().isEmpty()
                        && tile.installedPart(index).getItem() instanceof IngressFilterItem) {
                    send(WorkbenchMenu.FILTER_CLICK + index);
                    return true;
                }
                return super.mouseClicked(mx, my, button);
            }
        }.stored(() -> tile.installedPart(index)).hover(slot -> description(index)).click((slot, mx, my) -> {
            send(WorkbenchMenu.SOCKET_CLICK + index + 1);
            return true;
        });
    }

    private List<Component> description(int index) {
        var part = tile.installedPart(index);
        var lines = new ArrayList<Component>();
        if (!part.isEmpty()) lines.add(part.getHoverName());
        else lines.add(index < 0 ? label("integral") : index == MachineUpgrades.EJECTION_SOCKET ? label("eject") : label("slot", index + 1));
        lines.add(label(part.isEmpty() ? "click_install" : "click_remove").copy().withStyle(ChatFormatting.GRAY));
        if (part.getItem() instanceof IngressFilterItem) lines.add(Component.translatable("menu.mekenthalpy.ingress.edit"));
        if (index == -1 && tile.workpiece().getItem() instanceof ProspectorItem) lines.add(VirtualMining.text("scan_tiers"));
        return lines;
    }

    private void updateSockets() {
        if (refill == null) return;
        refill.setMessage(label(tile.augmentMode() ? "refill_paused" : "refill_on"));
        sockets.getFirst().visible = bench().socketVisible(-1);
        int count = bench().socketCount();
        int start = count <= 6 ? 52 : 7;
        int displayed = 0;
        for (int i = 0; i < MachineUpgrades.AUGMENT_SLOT_COUNT; i++) {
            var slot = sockets.get(i + 1);
            slot.visible = bench().socketVisible(i);
            if (!slot.visible) continue;
            int x = start + displayed++ * 18;
            if (x != slot.getRelativeX()) slot.move(x - slot.getRelativeX(), 0);
        }
    }

    @Override
    public void containerTick() {
        super.containerTick();
        if (repairTank != null) repairTank.visible = tile.service() == 1 || !tile.fluid().isEmpty();
        updateSockets();
    }

    @Override
    protected void drawForegroundText(GuiGraphics graphics, int mouseX, int mouseY) {
        renderTitleText(graphics);
        renderInventoryText(graphics);
        if (tile.tinker()) {
            if (bench().socketVisible(-1)) graphics.drawString(font, label("integral"), 32, 78, 0xFF393939, false);
            int count = bench().socketCount();
            if (count > 0 && count <= 6) graphics.drawString(font, label("sockets"), 10, 100, 0xFF393939, false);
            if (count == 0 && bench().socketVisible(-1)) graphics.drawString(font, label("shift_hint"), 10, 100, 0xFF393939, false);
        }
        super.drawForegroundText(graphics, mouseX, mouseY);
    }

    private static Component label(String key, Object... params) {
        return Component.translatable("menu.mekenthalpy.workbench." + key, params);
    }
}
