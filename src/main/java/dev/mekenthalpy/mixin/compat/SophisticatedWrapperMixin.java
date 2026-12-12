package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import java.util.function.Supplier;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper;
import net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler;
import net.p3pp3rf1y.sophisticatedcore.upgrades.stack.StackUpgradeItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.StorageWrapper", remap = false)
abstract class SophisticatedWrapperMixin implements SophisticatedHolding.Wrapper {
    @Shadow private InventoryHandler inventoryHandler;
    @Shadow private IStorageWrapper linkedStorage;
    @Unique private Supplier<ItemEnchantments> mekenthalpy$holdingSource = () -> ItemEnchantments.EMPTY;

    @Override
    public void mekenthalpy$bindHolding(Supplier<ItemEnchantments> source) {
        mekenthalpy$holdingSource = source;
    }

    @Override
    public ItemEnchantments mekenthalpy$holding() {
        return linkedStorage == null ? mekenthalpy$holdingSource.get() : ItemEnchantments.EMPTY;
    }

    @Override
    public void mekenthalpy$refreshHoldingLimit() {
        if (inventoryHandler != null && linkedStorage == null) {
            int limit = StackUpgradeItem.getInventorySlotLimit((IStorageWrapper) (Object) this);
            if (limit != inventoryHandler.getBaseSlotLimit()) {
                inventoryHandler.setBaseSlotLimit(limit);
            }
        }
    }
}
