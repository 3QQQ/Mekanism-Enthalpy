package dev.mekenthalpy.integration.thermal;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

public final class MekFilterClicks {
    private MekFilterClicks() {
    }

    public static void use(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getEntity().isSpectator()) {
            return;
        }
        var stack = event.getItemStack();
        var type = MekThermalPart.forStack(stack);
        if ((type == MekThermalPart.ITEM_FILTER || type == MekThermalPart.FLUID_FILTER) && ThermalEndpoints.available()) {
            if (event.getEntity() instanceof ServerPlayer player && !CofhParts.openFilter(player, stack)) {
                return;
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        }
    }
}
