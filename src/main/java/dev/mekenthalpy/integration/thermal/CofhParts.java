package dev.mekenthalpy.integration.thermal;

import cofh.core.util.control.ISecurableTile;
import cofh.core.util.helpers.AugmentDataHelper;
import cofh.lib.common.inventory.ItemStorageCoFH;
import cofh.lib.util.constants.NBTTags;
import cofh.thermal.lib.common.block.entity.MachineBlockEntity;
import cofh.thermal.lib.util.ThermalEnergyHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;

public final class CofhParts {
    private CofhParts() {
    }

    public interface MachineCharger {
        ItemStorageCoFH mekenthalpy$chargeSlot();
    }

    public static LazyOptional<? extends IEnergyStorage> nativeItemEnergy(ItemStack stack) {
        return stack.getCapability(ThermalEnergyHelper.getBaseEnergySystem());
    }

    public static boolean isProcessingMachine(BlockEntity tile) {
        return tile instanceof MachineBlockEntity;
    }

    public static boolean canAccess(BlockEntity tile, Player player) {
        return tile instanceof ISecurableTile secure && secure.securityControl().canAccess(player);
    }

    public static double storageMultiplier(ItemStack component, ItemStack coil) {
        if (component.isEmpty()) {
            return 1;
        }
        // Query the registered item's attributes without user-supplied stack NBT.
        return multiplier(component, NBTTags.TAG_AUGMENT_BASE_MOD)
                * multiplier(coil, NBTTags.TAG_AUGMENT_RF_STORAGE);
    }

    private static double multiplier(ItemStack part, String key) {
        if (part.isEmpty()) {
            return 1;
        }
        var data = AugmentDataHelper.getAugmentData(part.getItem().getDefaultInstance());
        if (data == null || !data.contains(key, Tag.TAG_ANY_NUMERIC)) {
            return 1;
        }
        double multiplier = data.getDouble(key);
        return Double.isFinite(multiplier) && multiplier >= 1 && multiplier <= 16 ? multiplier : 1;
    }
}
