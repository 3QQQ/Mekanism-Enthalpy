package dev.mekenthalpy.integration.thermal;

import cofh.lib.common.inventory.SlotCoFH;
import dev.mekenthalpy.factory.RedstoneFactoryTile;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import java.util.ArrayList;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class FactoryAugmentSlots {
    private FactoryAugmentSlots() {
    }

    public static Slot create(Container inventory, int socket, Variant variant, RedstoneFactoryTile tile) {
        return new SlotCoFH(inventory, socket, -1000, -1000, 1) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                if (tile != null) {
                    return tile.canModifyAugment(socket, stack);
                }
                var others = new ArrayList<ItemStack>(inventory.getContainerSize() - 1);
                for (int i = 0; i < inventory.getContainerSize(); i++) {
                    if (i != socket) {
                        others.add(FactoryThermalAugments.canonical(inventory.getItem(i)));
                    }
                }
                return FactoryThermalAugments.accepts(variant, stack, others);
            }

            @Override
            public boolean mayPickup(Player player) {
                return tile == null || tile.canAccess(player) && tile.canModifyAugment(socket, ItemStack.EMPTY);
            }
        }.setEnabled(() -> false);
    }
}
