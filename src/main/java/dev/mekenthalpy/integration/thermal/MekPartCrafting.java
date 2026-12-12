package dev.mekenthalpy.integration.thermal;

import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.NBTConstants;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.recipe.upgrade.ItemRecipeData;
import mekanism.common.util.ItemDataUtils;
import mekanism.common.util.StorageUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

public final class MekPartCrafting {
    private MekPartCrafting() {
    }

    public static boolean hasParts(CraftingContainer grid) {
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            if (MekCarriedParts.read(grid.getItem(slot)) != null) {
                return true;
            }
        }
        return false;
    }

    public static ItemStack transfer(CraftingContainer grid, ItemStack output) {
        if (output.isEmpty()) {
            return output;
        }
        ItemStack donor = ItemStack.EMPTY;
        CompoundTag snapshot = null;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            var candidate = grid.getItem(slot);
            var parts = MekCarriedParts.read(candidate);
            if (parts != null) {
                if (!donor.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                donor = candidate;
                snapshot = parts;
            }
        }
        if (snapshot == null) {
            return output;
        }
        if (output.getCount() != 1 || MekCarriedParts.read(output) != null) {
            return ItemStack.EMPTY;
        }
        var source = MekCarriedParts.device(donor);
        var target = MekCarriedParts.device(output);
        if (source == null || target == null) {
            return ItemStack.EMPTY;
        }
        var kind = MekComponentHost.find(target);
        var installed = MachineParts.get(target);
        if (kind == null || kind != MekComponentHost.find(source) || installed == null) {
            return ItemStack.EMPTY;
        }

        var containers = target.getEnergyContainers(null);
        var baseCapacity = containers.size() == 1 ? containers.get(0).getMaxEnergy().copy() : null;
        installed.deserializeNBT(snapshot);
        if (installed.copyAt(0).isEmpty() || !installed.serializeNBT().equals(snapshot)) {
            return ItemStack.EMPTY;
        }
        if (kind.supportsCoil() && (baseCapacity == null
                || !transferEnergy(grid, output, baseCapacity.multiply(installed.storageMultiplier())))) {
            return ItemStack.EMPTY;
        }
        MekCarriedParts.write(output, target.getType(), snapshot);
        return output;
    }

    // Mekanism's normal transfer can truncate energy to the bare result's capacity.
    private static boolean transferEnergy(CraftingContainer grid, ItemStack output, FloatingLong capacity) {
        var energy = BasicEnergyContainer.create(capacity, null);
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            var ingredient = grid.getItem(slot);
            if (!ingredient.hasTag()) {
                continue;
            }
            var charge = StorageUtils.getStoredEnergyFromNBT(ingredient);
            if (!energy.insert(charge, Action.EXECUTE, AutomationType.INTERNAL).isZero()) {
                return false;
            }
        }
        if (energy.getEnergy().greaterThan(StorageUtils.getStoredEnergyFromNBT(output))) {
            ItemDataUtils.writeContainers(output, NBTConstants.ENERGY_CONTAINERS, List.of(energy));
        }
        return true;
    }

    // Extras bins are a sibling of ItemBlockBin. The native recipe treats them as 64-item slots.
    public static boolean transferExtraBin(CraftingContainer grid, ItemStack output) {
        var key = ForgeRegistries.ITEMS.getKey(output.getItem());
        if (key == null || !key.getNamespace().equals("mekanism_extras") || MekComponentHost.storageKind(key) != MekComponentHost.BIN
                || output.getCount() != 1 || !ItemDataUtils.getList(output, NBTConstants.ITEMS).isEmpty()) {
            return false;
        }
        ItemStack donor = ItemStack.EMPTY;
        for (int index = 0; index < grid.getContainerSize(); index++) {
            var ingredient = grid.getItem(index);
            if (!ingredient.hasTag() || ItemDataUtils.getList(ingredient, NBTConstants.ITEMS).isEmpty()) {
                continue;
            }
            if (!donor.isEmpty() || MekComponentHost.storageKind(ForgeRegistries.ITEMS.getKey(ingredient.getItem())) != MekComponentHost.BIN) {
                return false;
            }
            donor = ingredient;
        }
        if (donor.isEmpty()) {
            return false;
        }
        var saved = ItemDataUtils.getList(donor, NBTConstants.ITEMS);
        var items = ItemRecipeData.readContents(saved);
        var target = MekCarriedParts.device(output);
        if (saved.size() != 1 || target == null || items.size() != 1 || target.getInventorySlots(null).size() != 1) {
            return false;
        }
        var slot = target.getInventorySlots(null).get(0);
        var stack = items.get(0).getStack();
        if (!stack.isEmpty() && (!slot.isItemValid(stack) || stack.getCount() > slot.getLimit(stack))) {
            return false;
        }
        ItemDataUtils.setList(output, NBTConstants.ITEMS, saved.copy());
        return true;
    }
}
