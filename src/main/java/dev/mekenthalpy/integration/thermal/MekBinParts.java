package dev.mekenthalpy.integration.thermal;

import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

public final class MekBinParts {
    private MekBinParts() {
    }

    public static void interact(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof TileEntityMekanism bin)
                || MekComponentHost.find(bin) != MekComponentHost.BIN || event.getFace() == bin.getDirection()) {
            return;
        }
        var parts = MachineParts.get(bin);
        var held = event.getItemStack();
        var type = MekThermalPart.forStack(held);
        boolean installing = parts != null && parts.supports(type);
        boolean removing = held.isEmpty() && parts != null && parts.hasParts();
        if (parts == null || !installing && !removing) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (event.getLevel().isClientSide || !parts.canEdit(player)) {
            return;
        }
        if (installing) {
            int socket = 0;
            if (!type.isComponent()) {
                for (socket = 1; socket < parts.slots() && !parts.copyAt(socket).isEmpty(); socket++) {
                    // The bin has no machine screen. Fill the next available augment slot.
                }
            }
            boolean installed = parts.install(socket, held);
            player.displayClientMessage(Component.translatable(installed ? "message.mekenthalpy.bin_part_inserted"
                    : "message.mekenthalpy.part_slot_full"), true);
        } else {
            int socket = parts.slots() - 1;
            while (socket > 0 && parts.copyAt(socket).isEmpty()) {
                socket--;
            }
            var part = parts.remove(socket);
            if (!part.isEmpty()) {
                player.setItemInHand(event.getHand(), part);
            }
            player.displayClientMessage(part.isEmpty() ? parts.removalBlocked(socket)
                    : Component.translatable("message.mekenthalpy.bin_part_removed"), true);
        }
    }
}

