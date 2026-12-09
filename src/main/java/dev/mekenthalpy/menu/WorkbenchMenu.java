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

public final class WorkbenchMenu extends MekanismTileContainer<WorkbenchTile> {
    public static final int MODE = 0;
    public static final int INSTALL_COMPONENT = 1;
    public static final int REMOVE_COMPONENT = 2;
    public static final int INSTALL_SOCKET = 3;
    public static final int REMOVE_SOCKET = 4;
    public static final int PREVIOUS = 5;
    public static final int NEXT = 6;
    public static final int EDIT_FILTER = 7;
    private int socket;

    public WorkbenchMenu(int id, Inventory player, WorkbenchTile tile) {
        super(WorkbenchBlocks.MENU, id, player, tile);
        if (tile.tinker()) {
            track(SyncableInt.create(() -> socket, value -> socket = value));
        }
    }

    public int socket() {
        return socket;
    }

    @Override
    public boolean clickMenuButton(Player player, int action) {
        var tile = getTileEntity();
        if (!(player instanceof ServerPlayer owner) || owner.containerMenu != this || !stillValid(owner) || !tile.tinker()
                || !IBlockSecurityUtils.INSTANCE.canAccess(owner, owner.level(), tile.getBlockPos())) {
            return false;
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
