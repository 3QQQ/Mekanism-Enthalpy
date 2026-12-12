package dev.mekenthalpy.integration.thermal;

import mekanism.common.block.interfaces.IHasTileEntity;
import mekanism.common.inventory.BinMekanismInventory;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.ForgeRegistries;

/** Component data on a dropped Mekanism device. Other block capabilities belong to their own providers. */
public final class MekCarriedParts {
    private static final String KEY = MachineParts.KEY.toString();

    private MekCarriedParts() {
    }

    static CompoundTag read(ItemStack stack) {
        if (!stack.hasTag() || !(stack.getItem() instanceof BlockItem)) {
            return null;
        }
        var data = BlockItem.getBlockEntityData(stack);
        if (data == null || !data.contains("ForgeCaps")) {
            return null;
        }
        var parts = data.getCompound("ForgeCaps").getCompound(KEY);
        return parts.isEmpty() ? null : parts;
    }

    static void write(ItemStack stack, BlockEntityType<?> type, CompoundTag parts) {
        var existing = BlockItem.getBlockEntityData(stack);
        var data = existing == null ? new CompoundTag() : existing.copy();
        var caps = data.getCompound("ForgeCaps");
        caps.put(KEY, parts.copy());
        data.put("ForgeCaps", caps);
        BlockItem.setBlockEntityData(stack, type, data);
    }

    public static MekComponentHost equippedStorage(ItemStack stack) {
        return read(stack) == null && HoldingSupport.deviceLevel(stack) == 0 ? null : MekComponentHost.storageKind(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    static TileEntityMekanism device(ItemStack item) {
        if (item.getItem() instanceof BlockItem block && block.getBlock() instanceof IHasTileEntity<?> factory
                && factory.createDummyBlockEntity() instanceof TileEntityMekanism tile) {
            return tile;
        }
        return null;
    }

    public static int binCapacity(ItemStack stack) {
        // Reading a native bin can normalize its slot index. Tooltip rendering must leave the held item intact.
        var inventory = BinMekanismInventory.create(stack.copy());
        if (inventory != null) {
            return inventory.getBinSlot().getLimit(ItemStack.EMPTY);
        }
        // Extras uses its own item inventory, but exposes its block slot through the Mekanism API.
        var bin = device(stack);
        if (bin == null || bin.getInventorySlots(null).isEmpty()) {
            return 0;
        }
        int base = bin.getInventorySlots(null).get(0).getLimit(ItemStack.EMPTY);
        return (int) Math.min(Integer.MAX_VALUE, base * multiplier(stack, MekComponentHost.BIN));
    }

    public static double multiplier(ItemStack stack, MekComponentHost kind) {
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (HoldingSupport.equipment(id)) {
            return HoldingSupport.factor(HoldingSupport.level(stack));
        }
        if (MekComponentHost.storageKind(id) != kind) {
            return 1;
        }
        var saved = read(stack);
        double component = saved != null && ThermalEndpoints.available() ? MachineParts.savedCapacity(saved, kind.supportsCoil()) : 1;
        if (component > 1 && (kind == MekComponentHost.FLUID_TANK || kind == MekComponentHost.CHEMICAL_TANK)) {
            component *= MachineParts.savedBuffer(saved, kind == MekComponentHost.FLUID_TANK);
        }
        return component * HoldingSupport.factor(HoldingSupport.level(stack));
    }

    public interface Storage {
        void mekenthalpy$setItemMultiplier(double multiplier);
    }

    public static void scale(Iterable<?> containers, double multiplier) {
        for (var container : containers) {
            if (MekComponentHost.unwrap(container) instanceof Storage storage) {
                storage.mekenthalpy$setItemMultiplier(multiplier);
            }
        }
    }
}
