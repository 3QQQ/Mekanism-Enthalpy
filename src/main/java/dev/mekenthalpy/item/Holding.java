package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.config.UpgradeServerConfig;
import java.math.BigDecimal;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Holding {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "holding");
    public static final TagKey<Item> CONTAINERS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/holding"));
    private static final DeferredRegister.DataComponents EFFECTS =
            DeferredRegister.createDataComponents(Registries.ENCHANTMENT_EFFECT_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<LevelBasedValue>> CAPACITY =
            EFFECTS.registerComponentType("holding_multiplier", builder -> builder.persistent(LevelBasedValue.CODEC));

    private Holding() {
    }

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
    }

    public static int capacity(ItemStack stack, int base, int upgraded) {
        return capacity(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), base, upgraded);
    }

    public static int capacity(ItemEnchantments enchantments, int base, int upgraded) {
        return (int) Math.min(Integer.MAX_VALUE, capacity(enchantments, (long) base, upgraded));
    }

    public static long capacity(ItemStack stack, long base, long upgraded) {
        return capacity(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), base, upgraded);
    }

    public static boolean present(ItemEnchantments enchantments) {
        return enchantments.entrySet().stream().anyMatch(entry -> entry.getIntValue() > 0 && entry.getKey().is(ID));
    }

    public static long capacity(ItemEnchantments enchantments, long base, long upgraded) {
        for (var entry : enchantments.entrySet()) {
            if (!entry.getKey().is(ID) || entry.getIntValue() < 1) {
                continue;
            }
            Enchantment enchantment = entry.getKey().value();
            var effect = enchantment.effects().get(CAPACITY.get());
            if (effect == null) {
                return upgraded;
            }
            double multiplier = effect.calculate(Math.min(enchantment.getMaxLevel(), entry.getIntValue()));
            if (!Double.isFinite(multiplier) || multiplier <= 1) {
                return upgraded;
            }
            var cap = BigDecimal.valueOf(base).multiply(UpgradeServerConfig.limits().maxCapacityMultiplier());
            var adjusted = BigDecimal.valueOf(upgraded).multiply(BigDecimal.valueOf(multiplier));
            return Math.max(upgraded, adjusted.min(cap).min(BigDecimal.valueOf(Long.MAX_VALUE)).longValue());
        }
        return upgraded;
    }
}
