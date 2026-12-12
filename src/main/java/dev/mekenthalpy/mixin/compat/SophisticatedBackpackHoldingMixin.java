package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedbackpacks.backpack.wrapper.BackpackWrapper", remap = false)
abstract class SophisticatedBackpackHoldingMixin implements SophisticatedHolding.SlotCapacity {
    @Shadow private InventoryHandler handler;
    @Shadow public abstract ItemStack getBackpack();

    @Unique private ItemEnchantments mekenthalpy$appliedHolding = ItemEnchantments.EMPTY;

    @Override
    public ItemEnchantments mekenthalpy$holding() {
        var backpack = getBackpack();
        return backpack.is(SophisticatedHolding.BACKPACKS) ? backpack.getEnchantments() : ItemEnchantments.EMPTY;
    }

    @Inject(method = {"getInventoryHandler", "getInventoryForInputOutput", "getInventoryForUpgradeProcessing"}, at = @At("RETURN"))
    private void mekenthalpy$refreshAfterEnchanting(CallbackInfoReturnable<?> cir) {
        // Automation and upgrades can reuse a filtered handler without reopening the backpack.
        var inventory = handler;
        if (inventory == null) {
            return;
        }
        var enchantments = mekenthalpy$holding();
        if (enchantments != mekenthalpy$appliedHolding) {
            mekenthalpy$appliedHolding = enchantments;
            int limit = StackUpgradeItem.getInventorySlotLimit((IStorageWrapper) (Object) this);
            if (limit != inventory.getBaseSlotLimit()) {
                inventory.setBaseSlotLimit(limit);
            }
        }
    }
}
