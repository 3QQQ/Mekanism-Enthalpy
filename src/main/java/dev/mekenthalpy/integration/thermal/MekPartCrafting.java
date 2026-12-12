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
            if (MekCarriedParts.read(grid.getItem(slot)) != null || HoldingSupport.deviceLevel(grid.getItem(slot)) > 0) {
                return true;
            }
        }
        return false;
    }

    public static void prepareStorage(CraftingContainer grid, ItemStack output) {
        var kind = MekComponentHost.storageKind(ForgeRegistries.ITEMS.getKey(output.getItem()));
        if (kind == null || output.getCount() != 1 || MekCarriedParts.read(output) != null) {
            return;
        }
        for (int i = 0; i < grid.getContainerSize(); i++) {
            var input = grid.getItem(i);
            if (!input.hasTag() || MekComponentHost.storageKind(ForgeRegistries.ITEMS.getKey(input.getItem())) != kind) {
                continue;
            }
            var parts = MekCarriedParts.read(input);
            HoldingSupport.restore(output, HoldingSupport.deviceLevel(input));
            if (parts != null) {
                var target = MekCarriedParts.device(output);
                if (target != null) {
                    MekCarriedParts.write(output, target.getType(), parts);
                }
            }
        }
    }

    public static ItemStack transfer(CraftingContainer grid, ItemStack output) {
        return transfer(grid, output, false);
    }

    public static ItemStack transfer(CraftingContainer grid, ItemStack output, boolean prepared) {
        if (output.isEmpty()) {
            return output;
        }
        ItemStack donor = ItemStack.EMPTY;
        CompoundTag snapshot = null;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            var candidate = grid.getItem(slot);
            var parts = MekCarriedParts.read(candidate);
            if (parts != null || HoldingSupport.deviceLevel(candidate) > 0) {
                if (!donor.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                donor = candidate;
                snapshot = parts;
            }
        }
        if (donor.isEmpty()) {
            return output;
        }
        var preloaded = MekCarriedParts.read(output);
        if (output.getCount() != 1 || preloaded != null && (!prepared || !preloaded.equals(snapshot))) {
            return ItemStack.EMPTY;
        }
        var source = MekCarriedParts.device(donor);
        var target = MekCarriedParts.device(output);
        if (source == null || target == null) {
            return ItemStack.EMPTY;
        }
        var kind = MekComponentHost.find(target);
        int holding = HoldingSupport.deviceLevel(donor);
        var installed = MachineParts.get(target);
        if (kind == null || kind != MekComponentHost.find(source) || snapshot != null && installed == null
                || HoldingSupport.deviceLevel(output) > 0 && HoldingSupport.deviceLevel(output) != holding) {
            return ItemStack.EMPTY;
        }

        var containers = target.getEnergyContainers(null);
        var baseCapacity = containers.size() == 1 ? containers.get(0).getMaxEnergy().copy() : null;
        double component = 1;
        if (snapshot != null) {
            installed.deserializeNBT(snapshot);
            if (installed.copyAt(0).isEmpty() || !installed.serializeNBT().equals(snapshot)) {
                return ItemStack.EMPTY;
            }
            component = installed.storageMultiplier();
        }
        if (kind.supportsCoil() && (baseCapacity == null
                || !transferEnergy(grid, output, baseCapacity.multiply(component * HoldingSupport.factor(holding))))) {
            return ItemStack.EMPTY;
        }
        if (snapshot != null) {
            MekCarriedParts.write(output, target.getType(), snapshot);
        }
        HoldingSupport.restore(output, holding);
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

    // MEK validates against the bare target tier. A carried component or enchantment can exceed that limit.
    // Extras bins are a sibling of ItemBlockBin and would otherwise be treated as ordinary 64-item slots.
    public static boolean transferExtraBin(CraftingContainer grid, ItemStack output) {
        var key = ForgeRegistries.ITEMS.getKey(output.getItem());
        if (key == null || MekComponentHost.storageKind(key) != MekComponentHost.BIN
                || !key.getNamespace().equals("mekanism_extras") && HoldingSupport.level(output) == 0 && MekCarriedParts.read(output) == null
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
        if (!stack.isEmpty() && (!slot.isItemValid(stack) || stack.getCount() > MekCarriedParts.binCapacity(output))) {
            return false;
        }
        ItemDataUtils.setList(output, NBTConstants.ITEMS, saved.copy());
        return true;
    }
}
