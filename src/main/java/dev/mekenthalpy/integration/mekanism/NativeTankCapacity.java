package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Capacity of the original tank; all storage, admission checks and side rules are still handled by its owner. */
public final class NativeTankCapacity {
    private final TileEntityMekanism tile;
    private final NativeStorageHolding.Kind kind;
    private final long base;
    private long clientCapacity;

    private NativeTankCapacity(TileEntityMekanism tile, NativeStorageHolding.Kind kind, long base) {
        this.tile = tile;
        this.kind = kind;
        this.base = base;
    }

    public interface Container {
        long mekenthalpy$baseCapacity();

        void mekenthalpy$setCapacity(NativeTankCapacity capacity);
    }

    @Nullable
    public static NativeTankCapacity bind(TileEntityMekanism tile, NativeStorageHolding.Kind kind, List<?> tanks) {
        if (NativeStorageHolding.kind(tile) == kind && tanks.size() == 1 && tanks.getFirst() instanceof Container container) {
            var capacity = new NativeTankCapacity(tile, kind, container.mekenthalpy$baseCapacity());
            container.mekenthalpy$setCapacity(capacity);
            return capacity;
        }
        return null;
    }

    public long get() {
        if (onClient() && clientCapacity > 0) return clientCapacity;
        long upgraded = base;
        if (tile.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !tile.isRemoved()
                && MachineUpgrades.hasInstalledParts(tile)) {
            var stats = MachineUpgrades.stats(tile);
            upgraded = kind == NativeStorageHolding.Kind.FLUID ? stats.processingFluidCapacity((int) base) : stats.processingChemicalCapacity(base);
        }
        long result = Holding.capacity(NativeStorageHolding.enchantments(tile), base, upgraded);
        return kind == NativeStorageHolding.Kind.FLUID ? Math.min(Integer.MAX_VALUE, result) : result;
    }

    public boolean onClient() {
        return tile.getLevel() != null && tile.getLevel().isClientSide();
    }

    public void track(MekanismContainer menu) {
        menu.track(SyncableLong.create(this::get, value -> clientCapacity = value));
    }

    public static long carried(ItemStack stack, long base) {
        long upgraded = MachineUpgrades.carriedTankCapacity(stack, base);
        return Holding.capacity(stack, base, upgraded);
    }

    public static int carried(ItemStack stack, int base) {
        return (int) Math.min(Integer.MAX_VALUE, carried(stack, (long) base));
    }

    public static BigDecimal ratio(TileEntityMekanism host, NativeStorageHolding.Kind kind) {
        var tanks = kind == NativeStorageHolding.Kind.FLUID ? host.getFluidTanks(null) : host.getChemicalTanks(null);
        if (tanks.size() != 1 || !(tanks.getFirst() instanceof Container container) || container.mekenthalpy$baseCapacity() <= 0) {
            return BigDecimal.ONE;
        }
        long current = kind == NativeStorageHolding.Kind.FLUID ? host.getFluidTanks(null).getFirst().getCapacity()
                : host.getChemicalTanks(null).getFirst().getCapacity();
        return BigDecimal.valueOf(current).divide(BigDecimal.valueOf(container.mekenthalpy$baseCapacity()), 3, RoundingMode.HALF_UP);
    }
}
