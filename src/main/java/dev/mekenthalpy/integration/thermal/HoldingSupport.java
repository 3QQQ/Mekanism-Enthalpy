package dev.mekenthalpy.integration.thermal;

import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.registries.ForgeRegistries;

/** Uses CoFH Core's actual Holding enchantment. No extra enchantment or optional mod classes on the common path. */
public final class HoldingSupport {
    public static final String KEY = "mekenthalpy:holding";
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("cofh_core", "holding");
    private static final Set<String> EQUIPMENT = Set.of("energy_tablet", "network_reader", "portable_teleporter",
            "seismic_reader", "atomic_disassembler", "electric_bow", "meka_tool", "free_runners", "free_runners_armored",
            "mekasuit_helmet", "mekasuit_bodyarmor", "mekasuit_pants", "mekasuit_boots", "scuba_tank", "jetpack",
            "jetpack_armored", "flamethrower", "gauge_dropper", "canteen");
    private static Enchantment enchantment;

    public interface Storage {
        int mekenthalpy$holding();
        void mekenthalpy$holding(int level);
    }

    public interface StorageCell {}
    public interface Cache {
        void mekenthalpy$rememberLimit(int limit, int level);
    }
    public interface Limit {
        void setBaseSlotLimit(int limit);
    }
    public interface Slots {
        int mekenthalpy$slotHolding();
    }

    public static boolean sophisticated(ResourceLocation id) {
        if (id == null) {
            return false;
        }
        return switch (id.getNamespace()) {
            case "sophisticatedstorage" -> id.getPath().matches("(?:limited_)?(?:(?:copper|iron|gold|diamond|netherite)_)?(?:chest|shulker_box|barrel(?:_[1-4])?)");
            case "sophisticatedbackpacks" -> id.getPath().matches("(?:(?:copper|iron|gold|diamond|netherite)_)?backpack");
            default -> false;
        };
    }

    private HoldingSupport() {
    }

    public static void register() {
        enchantment = ForgeRegistries.ENCHANTMENTS.getValue(ID);
        if (enchantment != null) {
            CofhHolding.register(enchantment);
        }
    }

    public static boolean equipment(ResourceLocation id) {
        return id != null && id.getNamespace().equals("mekanism") && EQUIPMENT.contains(id.getPath());
    }

    public static boolean canEnchantEquipment(ItemStack stack) {
        return enchantment != null && stack.getCount() == 1 && equipment(ForgeRegistries.ITEMS.getKey(stack.getItem()))
                && enchantment.canApplyAtEnchantingTable(stack);
    }

    public static int level(ItemStack stack) {
        if (enchantment == null || stack.isEmpty() || stack.getCount() != 1 || !stack.isEnchanted()) {
            return 0;
        }
        // Capability initialization can already be in progress. Read only the ordinary enchantment list here.
        var tags = stack.getEnchantmentTags();
        for (int i = 0; i < tags.size(); i++) {
            var tag = tags.getCompound(i);
            if (ID.toString().equals(tag.getString("id"))) {
                return Math.max(0, Math.min(255, tag.getInt("lvl")));
            }
        }
        return 0;
    }

    public static int level(BlockEntity tile) {
        return tile instanceof Storage storage ? storage.mekenthalpy$holding() : 0;
    }

    public static int deviceLevel(ItemStack stack) {
        return MekComponentHost.storageKind(ForgeRegistries.ITEMS.getKey(stack.getItem())) != null ? level(stack) : 0;
    }

    public static int read(CompoundTag tag) {
        return Math.min(255, Math.max(0, tag.getInt(KEY)));
    }

    public static double factor(int level) {
        return 1 + 0.5 * level;
    }

    public static long scale(long value, int level) {
        if (level <= 0 || value <= 0) {
            return value;
        }
        // Avoid precision loss at very large addon tiers, including long-sized chemical tanks.
        long half = value / 2;
        long remainder = value % 2 * level / 2;
        return (Long.MAX_VALUE - value - remainder) / level < half ? Long.MAX_VALUE : value + half * level + remainder;
    }

    public static int scale(int value, int level) {
        return (int) Math.min(Integer.MAX_VALUE, scale((long) value, level));
    }

    public static void place(BlockEntity tile, int level) {
        if (tile instanceof Storage storage && MekComponentHost.storageKind(ForgeRegistries.BLOCKS.getKey(tile.getBlockState().getBlock())) != null) {
            storage.mekenthalpy$holding(level);
        }
    }

    public static void restore(ItemStack stack, int level) {
        if (enchantment != null && level > 0 && stack.getCount() == 1 && level(stack) == 0) {
            stack.enchant(enchantment, level);
        }
    }
}
