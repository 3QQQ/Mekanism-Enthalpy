package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import mekanism.common.content.transporter.TransporterManager;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(value = TransporterManager.class, remap = false)
abstract class SophisticatedStorageTransporterMixin {
    @Unique private static final String SOPHISTICATED_STORAGE_HANDLER =
            "net.p3pp3rf1y.sophisticatedcore.inventory.CachedFailedInsertInventoryHandler";

    @WrapOperation(method = "simulateInsert", at = @At(value = "INVOKE",
            target = "Lmekanism/common/content/transporter/TransporterManager$InventoryInfo;getSlotLimit(Lnet/neoforged/neoforge/items/IItemHandler;I)I"))
    private static int mekenthalpy$checkItemSpecificLimit(@Coerce Object inventory, IItemHandler handler, int slot, Operation<Integer> original,
            @Local(argsOnly = true) ItemStack stack, @Local(index = 3) int count) {
        int genericLimit = original.call(inventory, handler, slot);
        if (genericLimit == 0 || !handler.getClass().getName().equals(SOPHISTICATED_STORAGE_HANDLER)) {
            return genericLimit;
        }
        var state = (TransporterInventoryAccessor) inventory;
        int predicted = state.mekenthalpy$predictedCounts()[slot];
        long requested = (long) predicted + count;
        if (requested <= genericLimit || requested > Integer.MAX_VALUE
                || predicted > 0 && !ItemStack.isSameItemSameComponents(state.mekenthalpy$items()[slot], stack)) {
            return genericLimit;
        }
        // The probe sees the real slot. Include all items already reserved by Mekanism's prediction.
        int actual = state.mekenthalpy$actualCounts()[slot];
        int toSimulate = (int) requested - actual;
        int remaining = handler.insertItem(slot, stack.copyWithCount(toSimulate), true).getCount();
        return Math.max(genericLimit, actual + toSimulate - remaining);
    }
}
