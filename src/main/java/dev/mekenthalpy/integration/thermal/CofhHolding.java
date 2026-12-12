package dev.mekenthalpy.integration.thermal;

import cofh.core.common.enchantment.HoldingEnchantment;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraftforge.registries.ForgeRegistries;

final class CofhHolding {
    private CofhHolding() {}

    static void register(Enchantment enchantment) {
        if (!(enchantment instanceof HoldingEnchantment holding) || !holding.isEnabled()) {
            return;
        }
        for (var item : ForgeRegistries.ITEMS.getValues()) {
            var id = ForgeRegistries.ITEMS.getKey(item);
            if (HoldingSupport.equipment(id) || MekComponentHost.storageKind(id) != null || item instanceof HoldingSupport.StorageCell
                    || HoldingSupport.sophisticated(id)) {
                HoldingEnchantment.addValidItem(item);
            }
        }
    }
}
