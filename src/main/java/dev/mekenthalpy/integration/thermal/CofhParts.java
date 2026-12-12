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
        var part = MekThermalPart.forStack(component);
        if (part == null || !part.isComponent()) {
            return 1;
        }
        // Follow Thermal Core's 2, 3, 4, 6, 8.5 progression beyond its three registered tiers.
        double base = switch (part) {
            case ATOMIC -> 6;
            case ANTIMATTER -> 8.5;
            default -> multiplier(component, NBTTags.TAG_AUGMENT_BASE_MOD);
        };
        var augment = MekThermalPart.forStack(coil);
        return augment != null && augment.isCoil() ? base * multiplier(coil, NBTTags.TAG_AUGMENT_RF_STORAGE) : base;
    }

    public static boolean openFilter(net.minecraft.server.level.ServerPlayer player, ItemStack stack) {
        return stack.getItem() instanceof cofh.core.util.filter.IFilterableItem filterable && filterable.openFilterGui(player, stack);
    }

    static java.util.function.Predicate<ItemStack> itemRules(ItemStack stack) {
        var filter = new cofh.core.util.filter.BaseItemFilter(15);
        if (stack.hasTag()) {
            filter.read(stack.getTag());
        }
        return filter.getItemRules();
    }

    static java.util.function.Predicate<net.minecraftforge.fluids.FluidStack> fluidRules(ItemStack stack) {
        var filter = new cofh.core.util.filter.BaseFluidFilter(15);
        if (stack.hasTag()) {
            filter.read(stack.getTag());
        }
        return filter.getFluidRules();
    }

    public static double tankMultiplier() {
        return multiplier(MekThermalPart.FLUID_BUFFER.stack(), NBTTags.TAG_AUGMENT_FLUID_STORAGE);
    }

    public static double transferMultiplier(ItemStack coil) {
        return multiplier(coil, NBTTags.TAG_AUGMENT_RF_XFER);
    }

    public static double energyUsage(ItemStack efficiency) {
        var data = AugmentDataHelper.getAugmentData(efficiency.getItem().getDefaultInstance());
        if (data == null || !data.contains(NBTTags.TAG_AUGMENT_MACHINE_ENERGY, Tag.TAG_ANY_NUMERIC)) {
            return 1;
        }
        double factor = data.getDouble(NBTTags.TAG_AUGMENT_MACHINE_ENERGY);
        // Keep the registered float's decimal value when converting to MEK's four-place energy units.
        return factor > 0 && factor <= 1 ? Double.parseDouble(Float.toString((float) factor)) : 1;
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
