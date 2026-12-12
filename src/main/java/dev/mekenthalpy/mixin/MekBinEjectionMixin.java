package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import mekanism.api.Action;
import mekanism.common.lib.inventory.TileTransitRequest;
import mekanism.common.tile.TileEntityBin;
import mekanism.common.tile.transmitter.TileEntityLogisticalTransporterBase;
import mekanism.common.util.WorldUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityBin.class, remap = false)
abstract class MekBinEjectionMixin {
    @Shadow private int delayTicks;

    @Inject(method = "onUpdateServer", at = @At("TAIL"))
    private void mekenthalpy$additionalRequests(CallbackInfo callback) {
        // The stock bin sets this delay immediately after the first request.
        if (delayTicks != 10) {
            return;
        }
        var tile = (TileEntityBin) (Object) this;
        var parts = MachineParts.get(tile);
        if (parts == null || !parts.bulkEjection() || !tile.getActive()) {
            return;
        }
        var slot = tile.getBinSlot();
        var target = WorldUtils.getTileEntity(tile.getLevel(), tile.getBlockPos().below());
        if (target == null) {
            return;
        }
        for (int requestIndex = 1; requestIndex < 8 && !slot.isEmpty(); requestIndex++) {
            var request = new TileTransitRequest(tile, net.minecraft.core.Direction.DOWN);
            request.addItem(slot.getBottomStack(), 0);
            var response = target instanceof TileEntityLogisticalTransporterBase transporter
                    ? transporter.getTransmitter().insert(tile, request, transporter.getTransmitter().getColor(), true, 0)
                    : request.addToInventory(target, net.minecraft.core.Direction.DOWN, 0, false);
            if (response.isEmpty()) {
                return;
            }
            slot.shrinkStack(response.getSendingAmount(), Action.EXECUTE);
        }
        delayTicks = slot.isEmpty() ? 2 : 0;
    }
}
