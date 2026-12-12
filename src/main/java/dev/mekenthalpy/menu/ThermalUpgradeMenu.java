package dev.mekenthalpy.menu;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.ThermalUpgradeHost;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Upgrade;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.slot.SlotOverlay;
import mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot;
import mekanism.common.inventory.slot.UpgradeInventorySlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public interface ThermalUpgradeMenu {
    State thermalUpgrades();

    interface Window {
        void uninstall(Upgrade upgrade, boolean all);
    }

    final class State {
        public static final int OPEN = 64;
        public static final int CLOSE = 65;
        public static final int REMOVE = 66;

        private final MachineParts parts;
        private final Player viewer;
        private final int supported;
        private final ThermalUpgradeHost host;
        private final VirtualInventoryContainerSlot input;
        private final VirtualInventoryContainerSlot output;
        private boolean open;

        public State(MachineParts parts, Player viewer, int supported) {
            this.parts = viewer.level().isClientSide() ? null : parts;
            this.viewer = viewer;
            this.supported = supported;
            host = this.parts == null ? new ThermalUpgradeHost(supported, null, null) : this.parts.upgradeHost();
            input = new PageSlot(host.getComponent().getUpgradeSlot());
            output = new PageSlot(host.getComponent().getUpgradeOutputSlot());
        }

        public ThermalUpgradeHost host() { return host; }
        public VirtualInventoryContainerSlot input() { return input; }
        public VirtualInventoryContainerSlot output() { return output; }
        public int supported() { return supported; }
        public boolean open() { return open; }
        public int installed(int slot) { return host.getComponent().getUpgrades(MachineParts.thermalUpgrade(slot)); }
        public int progress() { return host.progress(); }

        public boolean isUpgradeSlot(Slot slot) {
            return slot == input || slot == output;
        }

        public List<DataSlot> trackers() {
            var trackers = new ArrayList<DataSlot>(supported + 1);
            for (int i = 0; i <= supported; i++) {
                int index = i;
                trackers.add(new DataSlot() {
                    @Override public int get() { return index == supported ? progress() : installed(index); }
                    @Override public void set(int value) {
                        if (parts == null) {
                            if (index == supported) {
                                host.syncProgress(value);
                            } else {
                                host.syncCount(index, value);
                            }
                        }
                    }
                });
            }
            return trackers;
        }

        public boolean handleButton(Player player, int button) {
            if (button < OPEN || button >= REMOVE + supported * 2
                    || player != viewer || parts != null && !parts.canEdit(viewer)) {
                return false;
            }
            if (button == OPEN || button == CLOSE) {
                open = button == OPEN;
                return true;
            }
            if (parts != null && open) {
                int selection = button - REMOVE;
                return parts.uninstallThermalUpgrade(selection / 2, selection % 2 == 1);
            }
            return false;
        }

        private boolean canUseSlots() {
            return open && (parts == null || parts.canEdit(viewer));
        }

        private final class PageSlot extends VirtualInventoryContainerSlot {
            private PageSlot(UpgradeInventorySlot slot) {
                super(slot, new SelectedWindowData(SelectedWindowData.WindowType.UPGRADE), SlotOverlay.UPGRADE,
                        slot.createContainerSlot()::set);
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return this == input && canUseSlots() && MachineParts.thermalUpgradeIndex(stack, supported) >= 0
                        && super.mayPlace(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return viewer == player && canUseSlots() && super.mayPickup(player);
            }

            @Override
            public boolean isActive() {
                // GuiVirtualSlot renders and handles this slot inside the native upgrade window.
                return false;
            }
        }
    }
}
