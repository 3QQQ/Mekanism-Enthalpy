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
        boolean installing = MekThermalPart.forStack(held) == MekThermalPart.HARDENED;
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
            boolean installed = parts.install(0, held);
            player.displayClientMessage(Component.translatable(installed ? "message.mekenthalpy.bin_part_inserted"
                    : "message.mekenthalpy.part_slot_full"), true);
        } else {
            var part = parts.remove(0);
            if (!part.isEmpty()) {
                player.setItemInHand(event.getHand(), part);
            }
            player.displayClientMessage(part.isEmpty() ? parts.removalBlocked(0)
                    : Component.translatable("message.mekenthalpy.bin_part_removed"), true);
        }
    }
}

