package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.math.BigDecimal;
import java.math.RoundingMode;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.item.ItemStack;

public final class NativeBinStorage {
    public interface Tier {
        int getStorage();
    }

    public interface Slot extends IInventorySlot {
        void mekenthalpy$bind(NativeBinStorage storage);
        int mekenthalpy$baseLimit();
        ItemStack getLockStack();
    }

    private final TileEntityMekanism tile;
    private final int base;
    private final MachineUpgrades.BinCapacity serverLimit = new MachineUpgrades.BinCapacity();
    private int clientLimit;

    public NativeBinStorage(TileEntityMekanism tile, int base) {
        this.tile = tile;
        this.base = base;
    }

    public int capacity() {
        if (tile.getLevel() != null && tile.getLevel().isClientSide() && clientLimit > 0) return clientLimit;
        return serverLimit.get(tile, base);
    }

    public void sync(int capacity) {
        clientLimit = capacity;
    }

    public static int carried(ItemStack bin, int base) {
        long upgraded = MachineUpgrades.carriedStorageCapacity(bin, base);
        return (int) Math.min(Integer.MAX_VALUE, Holding.capacity(bin, (long) base, upgraded));
    }

    public static BigDecimal ratio(TileEntityMekanism tile) {
        if (tile.getInventorySlots(null).getFirst() instanceof Slot slot && slot.mekenthalpy$baseLimit() > 0) {
            return BigDecimal.valueOf(slot.getLimit(ItemStack.EMPTY)).divide(BigDecimal.valueOf(slot.mekenthalpy$baseLimit()), 3, RoundingMode.HALF_UP);
        }
        return BigDecimal.ONE;
    }
}
