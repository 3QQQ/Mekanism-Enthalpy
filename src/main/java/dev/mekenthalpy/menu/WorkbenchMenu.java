package dev.mekenthalpy.menu;

import dev.mekenthalpy.machine.WorkbenchBlocks;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.Locale;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class WorkbenchMenu extends MekanismTileContainer<WorkbenchTile> {
    public static final int MODE = 0;
    public static final int INSTALL_COMPONENT = 1;
    public static final int REMOVE_COMPONENT = 2;
    public static final int INSTALL_SOCKET = 3;
    public static final int REMOVE_SOCKET = 4;
    public static final int PREVIOUS = 5;
    public static final int NEXT = 6;
    public static final int EDIT_FILTER = 7;
    public static final int SOCKET_CLICK = 16;
    public static final int FILTER_CLICK = 32;
    public static final int EXTRA_HEIGHT = 44;
    private final MachineUpgrades.WorkbenchSlots slotsForItem = new MachineUpgrades.WorkbenchSlots();
    private int visibleSlots;
    private int socket;

    public WorkbenchMenu(int id, Inventory player, WorkbenchTile tile) {
        super(WorkbenchBlocks.MENU, id, player, tile);
        if (tile.tinker()) {
            track(SyncableInt.create(() -> socket, value -> socket = value));
            track(SyncableInt.create(this::mask, value -> visibleSlots = value));
        }
    }

    @Override
    protected int getInventoryYOffset() {
        return super.getInventoryYOffset() + (getTileEntity().tinker() ? EXTRA_HEIGHT : 0);
    }

    private int mask() {
        var tile = getTileEntity();
        return tile.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                ? slotsForItem.visible(level, tile.workpiece()) : visibleSlots;
    }

    public boolean socketVisible(int index) {
        if (index < -1 || index >= MachineUpgrades.AUGMENT_SLOT_COUNT) return false;
        return (mask() & (index < 0 ? MachineUpgrades.WorkbenchSlots.INTEGRAL : 1 << index)) != 0;
    }

    public int socketCount() {
        return Integer.bitCount(mask() & (MachineUpgrades.WorkbenchSlots.INTEGRAL - 1));
    }

    private static boolean accessible(ServerPlayer owner, WorkbenchMenu menu) {
        var bench = menu.getTileEntity();
        return owner.containerMenu == menu && menu.stillValid(owner) && bench.tinker()
                && IBlockSecurityUtils.INSTANCE.canAccess(owner, owner.level(), bench.getBlockPos());
    }

    private static void explain(ServerPlayer owner, MachineUpgrades.InstallResult result) {
        if (result != MachineUpgrades.InstallResult.INSTALLED) {
            owner.displayClientMessage(Component.translatable("message.mekenthalpy.install." + result.name().toLowerCase(Locale.ROOT)), true);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slotId) {
        var tile = getTileEntity();
        if (!tile.tinker() || slotId < 2 || slotId >= slots.size() || tile.workpiece().isEmpty()) {
            return super.quickMoveStack(player, slotId);
        }
        var source = slots.get(slotId);
        var stack = source.getItem();
        if (source.container == player.getInventory() && source.mayPickup(player) && !stack.isEmpty()) {
            // Wait for the authoritative edit instead of predicting a move to the staging slot.
            if (!(player instanceof ServerPlayer owner) || !accessible(owner, this)) return ItemStack.EMPTY;
            if (MachineUpgrades.isMachinePart(owner.serverLevel(), stack)) {
                int index = -1;
                if (!MachineUpgrades.isIntegral(owner.serverLevel(), stack)) {
                    if (MachineUpgrades.isBulkEjectionAugment(stack)) index = MachineUpgrades.EJECTION_SOCKET;
                    else {
                        index = 0;
                        int end = MachineUpgrades.SOCKET_COUNT;
                        while (index < end && (!socketVisible(index) || !tile.installedPart(index).isEmpty())) index++;
                        if (index == end) {
                            explain(owner, MachineUpgrades.InstallResult.NO_FREE_SOCKET);
                            return ItemStack.EMPTY;
                        }
                    }
                }
                var result = tile.installFrom(owner, index, stack);
                if (result == MachineUpgrades.InstallResult.INSTALLED) {
                    if (stack.isEmpty() && source.getItem() == stack) source.setByPlayer(ItemStack.EMPTY);
                    source.setChanged();
                    broadcastChanges();
                } else explain(owner, result);
                // A single Shift-click installs exactly one part, including stackable augments.
                return ItemStack.EMPTY;
            }
        }
        return super.quickMoveStack(player, slotId);
    }

    private boolean socketClick(ServerPlayer player, int index) {
        var tile = getTileEntity();
        if (tile.workpiece().isEmpty() || !socketVisible(index)) return false;
        if (!getCarried().isEmpty()) {
            explain(player, tile.installFrom(player, index, getCarried()));
            if (getCarried().isEmpty()) setCarried(ItemStack.EMPTY);
        } else if (!tile.installedPart(index).isEmpty()) {
            var removed = tile.removeToCursor(player, index);
            if (removed.isEmpty()) player.displayClientMessage(Component.translatable("message.mekenthalpy.workbench.remove"), true);
            else setCarried(removed);
        } else if (!tile.stagedPart().isEmpty()) {
            explain(player, tile.installFrom(player, index, tile.stagedPart()));
        } else return false;
        broadcastChanges();
        return true;
    }

    public int socket() {
        return socket;
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        var tile = getTileEntity();
        if (!(player instanceof ServerPlayer owner) || !accessible(owner, this)) return false;
        if (action >= SOCKET_CLICK && action <= SOCKET_CLICK + MachineUpgrades.AUGMENT_SLOT_COUNT) {
            return socketClick(owner, action - SOCKET_CLICK - 1);
        }
        if (action >= FILTER_CLICK && action < FILTER_CLICK + MachineUpgrades.SOCKET_COUNT) {
            int index = action - FILTER_CLICK;
            if (!getCarried().isEmpty() || !socketVisible(index)
                    || !(tile.installedPart(index).getItem() instanceof dev.mekenthalpy.item.filter.IngressFilterItem)) return false;
            if (!tile.augmentMode()) tile.toggleMode();
            socket = index;
            return IngressFilterMenu.openWorkbench(owner, tile, index);
        }
        if (action == MODE) {
            tile.toggleMode();
            return true;
        }
        if (!tile.augmentMode()) {
            return false;
        }
        if (action == EDIT_FILTER) {
            return getCarried().isEmpty() && IngressFilterMenu.openWorkbench(owner, tile, socket);
        }
        switch (action) {
            case INSTALL_COMPONENT, INSTALL_SOCKET -> {
                var result = tile.attachPart(owner, action == INSTALL_COMPONENT ? -1 : socket);
                if (result != MachineUpgrades.InstallResult.INSTALLED) {
                    owner.displayClientMessage(Component.translatable("message.mekenthalpy.install." + result.name().toLowerCase(Locale.ROOT)), true);
                }
            }
            case REMOVE_COMPONENT, REMOVE_SOCKET -> {
                if (!tile.detachPart(owner, action == REMOVE_COMPONENT ? -1 : socket)) {
                    owner.displayClientMessage(Component.translatable("message.mekenthalpy.workbench.remove"), true);
                }
            }
            case PREVIOUS -> socket = Math.floorMod(socket - 1, MachineUpgrades.AUGMENT_SLOT_COUNT);
            case NEXT -> socket = (socket + 1) % MachineUpgrades.AUGMENT_SLOT_COUNT;
            default -> {
                return false;
            }
        }
        return true;
    }
}
