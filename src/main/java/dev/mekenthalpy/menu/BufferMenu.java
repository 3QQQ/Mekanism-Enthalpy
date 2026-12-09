package dev.mekenthalpy.menu;

import dev.mekenthalpy.machine.BufferBlocks;
import dev.mekenthalpy.machine.BufferTile;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public final class BufferMenu extends MekanismTileContainer<BufferTile> {
    private static final int ACTIONS_PER_RULE = 5;
    private static final int BATCH_BUTTON = 2 * ACTIONS_PER_RULE;
    private static final int SLOT_MODE_BUTTON = BATCH_BUTTON + 2;
    private static final int MATCH_BUTTON = SLOT_MODE_BUTTON + 2;
    private static final int FIRST_SLOT_BUTTON = MATCH_BUTTON + 2;
    private static final int MAX_BUTTON = FIRST_SLOT_BUTTON + 8 * ACTIONS_PER_RULE - 1;

    public BufferMenu(int id, Inventory inventory, BufferTile tile) {
        super(BufferBlocks.MENU, id, inventory, tile);
    }

    public static int sampleButton(int bay) {
        return sampleButton(bay, -1);
    }

    public static int sampleButton(int bay, int slot) {
        return slot < 0 ? bay * ACTIONS_PER_RULE : FIRST_SLOT_BUTTON + (bay * 4 + slot) * ACTIONS_PER_RULE;
    }

    public static int targetButton(int bay, boolean increase, boolean fast) {
        return targetButton(bay, -1, increase, fast);
    }

    public static int targetButton(int bay, int slot, boolean increase, boolean fast) {
        return sampleButton(bay, slot) + (increase ? 2 : 1) + (fast ? 2 : 0);
    }

    public static int batchButton(int bay) {
        return BATCH_BUTTON + bay;
    }

    public static int slotModeButton(int bay) {
        return SLOT_MODE_BUTTON + bay;
    }

    public static int matchButton(int bay) {
        return MATCH_BUTTON + bay;
    }

    @Override
    public boolean clickMenuButton(Player player, int button) {
        var tile = getTileEntity();
        if (!(player instanceof ServerPlayer owner) || owner.containerMenu != this || !stillValid(owner) || !canPlayerAccess(owner)
                || tile.variant() != BufferBlocks.Variant.ITEMS || button < 0 || button > MAX_BUTTON) {
            return false;
        }
        if (button >= MATCH_BUTTON && button < FIRST_SLOT_BUTTON) {
            int bay = button - MATCH_BUTTON;
            return tile.stockPerSlot(bay) && reportConflict(owner, tile.configureItemOnly(bay, !tile.stockItemOnly(bay)));
        }
        if (button >= SLOT_MODE_BUTTON && button < MATCH_BUTTON) {
            int bay = button - SLOT_MODE_BUTTON;
            return reportConflict(owner, tile.configurePerSlot(bay, !tile.stockPerSlot(bay)));
        }
        if (button >= BATCH_BUTTON && button < SLOT_MODE_BUTTON) {
            int bay = button - BATCH_BUTTON;
            return tile.configureBatchMode(bay, !tile.stockBatchMode(bay));
        }
        boolean perSlot = button >= FIRST_SLOT_BUTTON;
        int edit = perSlot ? button - FIRST_SLOT_BUTTON : button;
        int rule = edit / ACTIONS_PER_RULE;
        int bay = perSlot ? rule / 4 : rule;
        int slot = perSlot ? rule % 4 : -1;
        if (tile.stockPerSlot(bay) != perSlot) {
            return false;
        }
        int action = edit % ACTIONS_PER_RULE;
        var oldSample = tile.stockFilter(bay, slot);
        if (action == 0) {
            var sample = getCarried();
            int target = tile.stockTarget(bay, slot);
            if (oldSample.isEmpty()) {
                target = perSlot ? sample.getCount() : 64;
            }
            return reportConflict(owner, tile.configureStock(bay, slot, sample, target));
        }
        if (!oldSample.isEmpty()) {
            int delta = switch (action) {
                case 1 -> -1;
                case 2 -> 1;
                case 3 -> -16;
                default -> 16;
            };
            return tile.configureStock(bay, slot, oldSample, tile.stockTarget(bay, slot) + delta);
        }
        return true;
    }

    private static boolean reportConflict(ServerPlayer player, boolean applied) {
        if (!applied) {
            player.displayClientMessage(Component.translatable("message.mekenthalpy.buffer.stock_conflict"), true);
        }
        return true;
    }
}
