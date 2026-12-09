package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractContainerMenu.class)
abstract class CarriedTankMenuSyncMixin {
    // Refresh the client-side capacity snapshot before vanilla compares and copies the slot or cursor for synchronization.
    @ModifyExpressionValue(method = {"sendAllDataToRemote", "broadcastChanges", "synchronizeCarriedToRemote"}, at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/Slot;getItem()Lnet/minecraft/world/item/ItemStack;"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;getCarried()Lnet/minecraft/world/item/ItemStack;")})
    private ItemStack mekenthalpy$syncCarriedStorage(ItemStack stack) {
        MachineUpgrades.syncCarriedStorage(stack);
        return stack;
    }
}
