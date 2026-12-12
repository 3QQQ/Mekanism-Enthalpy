package dev.mekenthalpy.integration.thermal;

import cofh.core.util.helpers.AugmentDataHelper;
import cofh.thermal.core.common.config.ThermalCoreConfig;
import cofh.thermal.lib.util.ThermalAugmentRules;
import cofh.thermal.lib.util.recipes.MachineProperties;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.FactorySpecialization;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import static cofh.core.util.helpers.AugmentableHelper.*;
import static cofh.lib.util.constants.NBTTags.*;

public record FactoryThermalAugments(MachineProperties recipe, double storage, double transfer, double rate, double fluidStorage, boolean cyclesInputs, boolean voidOverflow,
                                     java.util.Set<FactorySpecialization> specializations,
                                     java.util.function.Predicate<ItemStack> itemFilter,
                                     java.util.function.Predicate<net.minecraftforge.fluids.FluidStack> fluidFilter) {
    private static final List<String> SUPPORTED = List.of(TAG_AUGMENT_BASE_MOD, TAG_AUGMENT_RF_STORAGE,
            TAG_AUGMENT_RF_XFER, TAG_AUGMENT_FLUID_STORAGE, TAG_AUGMENT_MACHINE_POWER, TAG_AUGMENT_MACHINE_SPEED, TAG_AUGMENT_MACHINE_ENERGY,
            TAG_AUGMENT_MACHINE_PRIMARY, TAG_AUGMENT_MACHINE_SECONDARY, TAG_AUGMENT_MACHINE_MIN_OUTPUT,
            TAG_AUGMENT_MACHINE_CATALYST, TAG_AUGMENT_MACHINE_XP, TAG_AUGMENT_FEATURE_RS_CONTROL,
            TAG_AUGMENT_FEATURE_XP_STORAGE, TAG_AUGMENT_FEATURE_SIDE_CONFIG, TAG_AUGMENT_FEATURE_CYCLE_PROCESS,
            TAG_AUGMENT_FEATURE_SECONDARY_NULL);

    public interface OutputRules {
        boolean mekenthalpy$canSort(int index);
    }

    public boolean specialized(Variant variant) {
        return specializations.stream().anyMatch(special -> special.supports(variant));
    }

    public static int configuredSlots() {
        return Math.max(0, Math.min(9, ThermalCoreConfig.machineAugments));
    }

    public static boolean accepts(Variant variant, ItemStack stack, List<ItemStack> otherSlots) {
        if (stack.isEmpty()) {
            return false;
        }
        var special = FactorySpecialization.type(stack);
        if (special != null) {
            return special.supports(variant) && otherSlots.stream().noneMatch(other -> FactorySpecialization.type(other) == special);
        }
        ItemStack original = canonical(stack);
        CompoundTag data = AugmentDataHelper.getAugmentData(original);
        var validator = variant.hasFluidTanks() ? ThermalAugmentRules.MACHINE_VALIDATOR : ThermalAugmentRules.MACHINE_NO_FLUID_VALIDATOR;
        var part = MekThermalPart.forStack(stack);
        if (part == MekThermalPart.ITEM_FILTER || part == MekThermalPart.FLUID_FILTER) {
            boolean hasInlet = part == MekThermalPart.ITEM_FILTER ? variant.inputSlots() > 0 : variant.hasFluidInput();
            return hasInlet && otherSlots.stream().noneMatch(other -> MekThermalPart.forStack(other) == part)
                    && validator.test(original, otherSlots.stream().map(FactoryThermalAugments::canonical).toList());
        }
        return data != null && validator.test(original, otherSlots.stream().map(FactoryThermalAugments::canonical).toList())
                && SUPPORTED.stream().anyMatch(data::contains)
                && (variant.process() != Process.WET_SIEVING || !data.contains(TAG_AUGMENT_MACHINE_PRIMARY)
                        && !data.contains(TAG_AUGMENT_MACHINE_SECONDARY) && !data.contains(TAG_AUGMENT_MACHINE_XP)
                        && !data.contains(TAG_AUGMENT_FEATURE_XP_STORAGE))
                && (variant.supportsCatalyst() || !data.contains(TAG_AUGMENT_MACHINE_CATALYST))
                && getAttributeMod(data, TAG_AUGMENT_RF_CREATIVE) <= 0
                && getAttributeMod(data, TAG_AUGMENT_FLUID_CREATIVE) <= 0
                && (FactorySpecialization.supportsCycle(variant) || getAttributeMod(data, TAG_AUGMENT_FEATURE_CYCLE_PROCESS) <= 0)
                && (FactorySpecialization.supportsOverflow(variant) || getAttributeMod(data, TAG_AUGMENT_FEATURE_SECONDARY_NULL) <= 0)
                && getAttributeModString(data, TAG_FILTER_TYPE).isEmpty();
    }

    public static ItemStack canonical(ItemStack stack) {
        return stack.isEmpty() ? ItemStack.EMPTY : stack.getItem().getDefaultInstance();
    }

    public static FactoryThermalAugments evaluate(List<ItemStack> items) {
        var attributes = new CompoundTag();
        setAttribute(attributes, TAG_AUGMENT_BASE_MOD, 1);
        setAttribute(attributes, TAG_AUGMENT_RF_STORAGE, 1);
        setAttribute(attributes, TAG_AUGMENT_RF_XFER, 1);
        setAttribute(attributes, TAG_AUGMENT_FLUID_STORAGE, 1);
        setAttribute(attributes, TAG_AUGMENT_MACHINE_POWER, 1);
        setAttribute(attributes, TAG_AUGMENT_MACHINE_SPEED, 1);
        java.util.function.Predicate<ItemStack> itemFilter = stack -> true;
        java.util.function.Predicate<net.minecraftforge.fluids.FluidStack> fluidFilter = stack -> true;
        var specializations = java.util.EnumSet.noneOf(FactorySpecialization.class);
        var recipe = new MachineProperties();
        recipe.resetAttributes();
        for (ItemStack current : items) {
            var special = FactorySpecialization.type(current);
            if (special != null) {
                specializations.add(special);
                continue;
            }
            var part = MekThermalPart.forStack(current);
            if (part == MekThermalPart.ITEM_FILTER) {
                itemFilter = CofhParts.itemRules(current);
            } else if (part == MekThermalPart.FLUID_FILTER) {
                fluidFilter = CofhParts.fluidRules(current);
            }
            CompoundTag augment = AugmentDataHelper.getAugmentData(canonical(current));
            if (augment == null) {
                continue;
            }
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_BASE_MOD);
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_RF_STORAGE);
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_RF_XFER);
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_FLUID_STORAGE);
            setAttributeFromAugmentAdd(attributes, augment, TAG_AUGMENT_MACHINE_POWER);
            setAttributeFromAugmentAdd(attributes, augment, TAG_AUGMENT_MACHINE_SPEED);
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_FEATURE_CYCLE_PROCESS);
            setAttributeFromAugmentMax(attributes, augment, TAG_AUGMENT_FEATURE_SECONDARY_NULL);
            recipe.setAttributesFromAugment(augment);
        }
        recipe.finalizeAttributes();
        double base = getAttributeMod(attributes, TAG_AUGMENT_BASE_MOD);
        double storage = base * getAttributeMod(attributes, TAG_AUGMENT_RF_STORAGE);
        double transfer = base * getAttributeMod(attributes, TAG_AUGMENT_RF_XFER);
        double rate = base * getAttributeMod(attributes, TAG_AUGMENT_MACHINE_POWER) * getAttributeMod(attributes, TAG_AUGMENT_MACHINE_SPEED);
        double fluidStorage = base * getAttributeMod(attributes, TAG_AUGMENT_FLUID_STORAGE);
        return new FactoryThermalAugments(recipe, Math.max(1, storage), Math.max(1, transfer), Math.max(.01, rate),
                Math.max(1, fluidStorage), getAttributeMod(attributes, TAG_AUGMENT_FEATURE_CYCLE_PROCESS) > 0,
                getAttributeMod(attributes, TAG_AUGMENT_FEATURE_SECONDARY_NULL) > 0, java.util.Set.copyOf(specializations), itemFilter, fluidFilter);
    }
}
