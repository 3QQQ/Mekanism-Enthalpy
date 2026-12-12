package dev.mekenthalpy.integration.thermal;

import com.mojang.logging.LogUtils;
import mekanism.api.NBTConstants;
import mekanism.api.chemical.IChemicalHandler;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.recipe.upgrade.ItemRecipeData;
import mekanism.common.util.ItemDataUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

/** Check only surplus contents. Empty storage and data within the unenchanted limit can be ground normally. */
public final class HoldingRemoval {
    private HoldingRemoval() {}

    public static void onPlace(GrindstoneEvent.OnPlaceItem event) {
        if (overCapacity(event.getTopItem()) || overCapacity(event.getBottomItem())) {
            event.setCanceled(true);
        }
    }

    public static boolean overCapacity(ItemStack original) {
        int holding = HoldingSupport.level(original);
        if (holding <= 0) {
            return false;
        }
        var id = ForgeRegistries.ITEMS.getKey(original.getItem());
        var device = MekComponentHost.storageKind(id);
        if (original.getItem() instanceof HoldingSupport.StorageCell) {
            return overCellLimit(original, holding);
        }
        if (HoldingSupport.sophisticated(id)) {
            return overSlotLimit(original, holding, id.getNamespace().equals("sophisticatedbackpacks"));
        }
        if (device == null && !HoldingSupport.equipment(id)) {
            return false;
        }
        var normal = original.copy();
        var enchantments = normal.getEnchantmentTags();
        for (int n = enchantments.size() - 1; n >= 0; n--) {
            if (HoldingSupport.ID.toString().equals(enchantments.getCompound(n).getString("id"))) {
                enchantments.remove(n);
            }
        }
        // Construct fresh capabilities on the copy, as the vanilla grindstone result does.
        normal = normal.copy();
        if (device == MekComponentHost.BIN) {
            var stored = ItemRecipeData.readContents(ItemDataUtils.getList(original, NBTConstants.ITEMS));
            int limit = MekCarriedParts.binCapacity(normal);
            return stored.stream().anyMatch(slot -> slot.getStack().getCount() > limit);
        }
        var oldEnergy = original.getCapability(Capabilities.STRICT_ENERGY).orElse(null);
        var newEnergy = normal.getCapability(Capabilities.STRICT_ENERGY).orElse(null);
        if (oldEnergy != null && newEnergy != null) {
            for (int index = 0; index < Math.min(oldEnergy.getEnergyContainerCount(), newEnergy.getEnergyContainerCount()); index++) {
                if (oldEnergy.getEnergy(index).greaterThan(newEnergy.getMaxEnergy(index))) {
                    return true;
                }
            }
        }
        var oldFluid = original.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElse(null);
        var newFluid = normal.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElse(null);
        if (oldFluid != null && newFluid != null) {
            for (int index = 0; index < Math.min(oldFluid.getTanks(), newFluid.getTanks()); index++) {
                if (oldFluid.getFluidInTank(index).getAmount() > newFluid.getTankCapacity(index)) {
                    return true;
                }
            }
        }
        return overTankLimit(original, normal, Capabilities.GAS_HANDLER) || overTankLimit(original, normal, Capabilities.INFUSION_HANDLER)
                || overTankLimit(original, normal, Capabilities.PIGMENT_HANDLER) || overTankLimit(original, normal, Capabilities.SLURRY_HANDLER);
    }

    private static <T extends IChemicalHandler<?, ?>> boolean overTankLimit(ItemStack original, ItemStack normal, Capability<T> cap) {
        var before = original.getCapability(cap).orElse(null);
        var after = normal.getCapability(cap).orElse(null);
        if (before != null && after != null) {
            for (int index = 0; index < Math.min(before.getTanks(), after.getTanks()); index++) {
                if (before.getChemicalInTank(index).getAmount() > after.getTankCapacity(index)) {
                    return true;
                }
            }
        }
        return false;
    }

    // Use optional public APIs only during an actual grindstone edit. No optional types on the common classpath.
    private static boolean overCellLimit(ItemStack original, int holding) {
        try {
            var api = Class.forName("appeng.api.storage.StorageCells");
            var cell = api.getMethod("getCellInventory", ItemStack.class, Class.forName("appeng.api.storage.cells.ISaveProvider"))
                    .invoke(null, original.copy(), null);
            if (cell != null) {
                long total = ((Number) cell.getClass().getMethod("getTotalBytes").invoke(cell)).longValue();
                long free = ((Number) cell.getClass().getMethod("getFreeBytes").invoke(cell)).longValue();
                long used = total - free;
                return used > total / HoldingSupport.factor(holding);
            }
        } catch (ReflectiveOperationException error) {
            LogUtils.getLogger().debug("Unable to query optional storage cell", error);
        }
        return false;
    }

    private static boolean overSlotLimit(ItemStack original, int holding, boolean backpack) {
        try {
            String owner = backpack ? "backpacks.api.CapabilityBackpackWrapper" : "storage.item.CapabilityStorageWrapper";
            var cap = (Capability<?>) Class.forName("net.p3pp3rf1y.sophisticated" + owner).getMethod("getCapabilityInstance").invoke(null);
            Object wrapper = original.copy().getCapability(cap).orElse(null);
            if (wrapper != null) {
                var handler = (IItemHandler) Class.forName("net.p3pp3rf1y.sophisticatedcore.api.IStorageWrapper")
                        .getMethod("getInventoryHandler").invoke(wrapper);
                var limit = Class.forName("net.p3pp3rf1y.sophisticatedcore.inventory.InventoryHandler")
                        .getMethod("getStackLimit", int.class, ItemStack.class);
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    var stack = handler.getStackInSlot(slot);
                    if (!stack.isEmpty() && stack.getCount() > Math.max(1, (int) limit.invoke(handler, slot, stack) / HoldingSupport.factor(holding))) {
                        return true;
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            LogUtils.getLogger().debug("Unable to query optional storage slots", error);
        }
        return false;
    }
}
