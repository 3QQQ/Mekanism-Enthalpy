package dev.mekenthalpy.integration.sophisticatedstorage;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.Holding;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class SophisticatedHolding {
    public static final TagKey<Item> CONTAINERS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/sophisticated_holding_storage"));
    public static final TagKey<Item> TANKS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/sophisticated_holding_tanks"));
    public static final TagKey<Item> BACKPACKS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/sophisticated_holding_backpacks"));
    private static final ThreadLocal<Double> TANK_SPLIT_MULTIPLIER = new ThreadLocal<>();

    private SophisticatedHolding() {
    }

    public static boolean canEnchant(ItemStack stack) {
        return stack.getCount() == 1 && supports(stack.getItem()) && stack.is(Holding.CONTAINERS);
    }

    public static boolean supports(Item item) {
        var holder = item.builtInRegistryHolder();
        return holder.is(CONTAINERS) || holder.is(TANKS) || holder.is(BACKPACKS);
    }

    public static ItemEnchantments enchantments(BlockEntity storage) {
        return supports(storage) ? storage.components().getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY)
                : ItemEnchantments.EMPTY;
    }

    public static boolean supports(BlockEntity storage) {
        return supports(storage.getBlockState().getBlock().asItem());
    }

    public static void setEnchantments(BlockEntity storage, ItemEnchantments enchantments) {
        storage.setComponents(DataComponentMap.builder().addAll(storage.components())
                .set(DataComponents.ENCHANTMENTS, enchantments.isEmpty() ? null : enchantments).build());
    }

    public static void copyToItem(BlockEntity storage, ItemStack stack) {
        if (supports(stack.getItem())) {
            var enchantments = enchantments(storage);
            if (Holding.present(enchantments)) {
                stack.set(DataComponents.ENCHANTMENTS, enchantments);
            }
        }
    }

    public static boolean sameHoldingLevel(ItemStack stack, BlockEntity neighbor) {
        return level(stack.getEnchantments()) == level(enchantments(neighbor));
    }

    public static boolean sameHoldingLevel(BlockEntity storage, BlockEntity neighbor) {
        return level(enchantments(storage)) == level(enchantments(neighbor));
    }

    private static int level(ItemEnchantments enchantments) {
        for (var entry : enchantments.entrySet()) {
            if (entry.getKey().is(Holding.ID)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    public static <T> T planTankSplit(double multiplier, Supplier<T> plan) {
        // The native static planner calculates each resulting section without a storage wrapper.
        var former = TANK_SPLIT_MULTIPLIER.get();
        TANK_SPLIT_MULTIPLIER.set(multiplier);
        try {
            return plan.get();
        } finally {
            if (former == null) {
                TANK_SPLIT_MULTIPLIER.remove();
            } else {
                TANK_SPLIT_MULTIPLIER.set(former);
            }
        }
    }

    public static double tankSplitMultiplier() {
        var multiplier = TANK_SPLIT_MULTIPLIER.get();
        return multiplier == null ? 1 : multiplier;
    }

    public interface SlotCapacity {
        ItemEnchantments mekenthalpy$holding();
    }

    public interface Wrapper extends SlotCapacity {
        void mekenthalpy$bindHolding(Supplier<ItemEnchantments> source);

        void mekenthalpy$refreshHoldingLimit();
    }

    public interface BlockStorage {
        void mekenthalpy$refreshHolding();
    }
}
