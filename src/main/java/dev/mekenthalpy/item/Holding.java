package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import java.math.BigDecimal;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.LevelBasedValue;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Holding {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "holding");
    public static final TagKey<Item> CONTAINERS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/holding"));
    public static final TagKey<Item> NATIVE_EQUIPMENT = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/native_holding_equipment"));
    public static final TagKey<Item> AE2_CELLS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "enchantable/ae2_holding_cells"));
    private static final DeferredRegister.DataComponents EFFECTS =
            DeferredRegister.createDataComponents(Registries.ENCHANTMENT_EFFECT_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final DeferredHolder<DataComponentType<?>, DataComponentType<LevelBasedValue>> CAPACITY =
            EFFECTS.registerComponentType("holding_multiplier", builder -> builder.persistent(LevelBasedValue.CODEC));

    private Holding() {
    }

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
        bus.addListener(Holding::addAe2CellPacks);
    }

    private static void addAe2CellPacks(AddPackFindersEvent event) {
        var mods = ModList.get();
        boolean chemicalCells = mods.isLoaded("appmek");
        boolean disks = mods.isLoaded("ae2things");
        if (chemicalCells) {
            addCellPack(event, "ae2_chemical_holding");
        }
        if (disks) {
            addCellPack(event, "ae2_disk_holding");
        }
        if (chemicalCells && disks) {
            addCellPack(event, "ae2_chemical_disk_holding");
        }
    }

    private static void addCellPack(AddPackFindersEvent event, String name) {
        // Some add-ons register placeholder items in place of cells when their key type or DISK provider is absent.
        event.addPackFinders(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "datapacks/" + name), PackType.SERVER_DATA,
                Component.translatable("pack.mekenthalpy." + name), PackSource.BUILT_IN, true, Pack.Position.BOTTOM);
    }

    public static boolean canEnchantNativeEquipment(ItemStack stack) {
        return stack.getCount() == 1 && stack.is(NATIVE_EQUIPMENT) && stack.is(CONTAINERS);
    }

    public static boolean canEnchantAe2Cell(ItemStack stack) {
        return stack.getCount() == 1 && stack.is(AE2_CELLS) && stack.is(CONTAINERS);
    }

    public static int capacity(ItemStack stack, int capacity) {
        return capacity(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), capacity);
    }

    public static int capacity(ItemEnchantments enchantments, int capacity) {
        return (int) Math.min(Integer.MAX_VALUE, capacity(enchantments, (long) capacity));
    }

    public static long capacity(ItemStack stack, long capacity) {
        return capacity(stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY), capacity);
    }

    public static boolean present(ItemEnchantments enchantments) {
        return enchantments.entrySet().stream().anyMatch(entry -> entry.getIntValue() > 0 && entry.getKey().is(ID));
    }

    public static long capacity(ItemEnchantments enchantments, long capacity) {
        double multiplier = capacityMultiplier(enchantments);
        if (multiplier <= 1 || capacity <= 0) {
            return capacity;
        }
        var adjusted = BigDecimal.valueOf(capacity).multiply(BigDecimal.valueOf(multiplier));
        return adjusted.min(BigDecimal.valueOf(Long.MAX_VALUE)).longValue();
    }

    public static double capacityMultiplier(ItemEnchantments enchantments) {
        for (var entry : enchantments.entrySet()) {
            if (!entry.getKey().is(ID) || entry.getIntValue() < 1) {
                continue;
            }
            Enchantment enchantment = entry.getKey().value();
            var effect = enchantment.effects().get(CAPACITY.get());
            if (effect == null) {
                return 1;
            }
            double multiplier = effect.calculate(entry.getIntValue());
            return Double.isFinite(multiplier) && multiplier > 1 ? multiplier : 1;
        }
        return 1;
    }
}
