package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.HoldingSupport;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MachineParts.Kind;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableDouble;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class MekMenuMixin {
    @Inject(method = "addContainerTrackers", at = @At("TAIL"))
    private void mekenthalpy$trackThermalParts(MekanismContainer menu, CallbackInfo callback) {
        var tile = (TileEntityMekanism) (Object) this;
        if (MekComponentHost.storageKind(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(tile.getBlockState().getBlock())) != null) {
            menu.track(mekanism.common.inventory.container.sync.SyncableInt.create(() -> HoldingSupport.level(tile), value -> HoldingSupport.place(tile, value)));
        }
        var parts = MachineParts.get(tile);
        if (parts != null && parts.kind() == Kind.MEKANISM) {
            menu.track(SyncableDouble.create(parts::storageMultiplier, parts::syncStorageMultiplier));
            for (int slot = 0; slot < parts.trackedSockets(); slot++) {
                int socket = slot;
                menu.track(SyncableItemStack.create(() -> parts.copyAt(socket), stack -> parts.syncSocket(socket, stack)));
            }
        }
    }
}
