package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = TileComponentEjector.class, remap = false)
abstract class MekBulkEjectorMixin {
    @Shadow @Final private TileEntityMekanism tile;
    @Shadow private int tickDelay;
    @Shadow private void outputItems(ConfigInfo info) {
        throw new AssertionError();
    }

    @Redirect(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/component/TileComponentEjector;outputItems(Lmekanism/common/tile/component/config/ConfigInfo;)V"))
    private void mekenthalpy$emit(TileComponentEjector ejector, ConfigInfo info) {
        var parts = MachineParts.get(tile);
        if (parts == null || !parts.bulkEjection()) {
            outputItems(info);
            return;
        }
        // Keep MEK's routing, transporter colours, response commit and addon hooks for each request.
        long before = mekenthalpy$outputCount(info);
        boolean moved = false;
        for (int request = 0; request < 8 && before > 0; request++) {
            outputItems(info);
            long after = mekenthalpy$outputCount(info);
            if (after >= before) {
                break;
            }
            before = after;
            moved = true;
        }
        tickDelay = moved ? 0 : before > 0 ? 11 : 1;
    }

    @Unique
    private long mekenthalpy$outputCount(ConfigInfo info) {
        long count = 0;
        for (var type : info.getSupportedDataTypes()) {
            if (type.canOutput() && info.getSlotInfo(type) instanceof InventorySlotInfo inventory) {
                for (var slot : inventory.getSlots()) {
                    count += slot.getCount();
                }
            }
        }
        return count;
    }
}
