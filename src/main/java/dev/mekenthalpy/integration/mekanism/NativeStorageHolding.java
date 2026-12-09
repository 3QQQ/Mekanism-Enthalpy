package dev.mekenthalpy.integration.mekanism;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.item.block.ItemBlockBin;
import mekanism.common.item.block.ItemBlockChemicalTank;
import mekanism.common.item.block.machine.ItemBlockFluidTank;
import mekanism.common.tier.BinTier;
import mekanism.common.tier.ChemicalTankTier;
import mekanism.common.tier.FluidTankTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class NativeStorageHolding {
    private static final Map<ResourceLocation, StorageTier> TIERS = storageTiers();

    public enum Kind {
        ENERGY("energy_cube"), FLUID("fluid_tank"), CHEMICAL("chemical_tank"), BIN("bin");

        private final String suffix;

        Kind(String suffix) {
            this.suffix = suffix;
        }
    }

    private record StorageTier(Kind kind, String namespace, int index) {
    }

    private static Map<ResourceLocation, StorageTier> storageTiers() {
        Map<ResourceLocation, StorageTier> tiers = new HashMap<>();
        addTiers(tiers, "mekanism", 0, List.of("basic", "advanced", "elite", "ultimate"));
        addTiers(tiers, "evolvedmekanism", 4, List.of("overclocked", "quantum", "dense", "multiversal"));
        addTiers(tiers, "mekanism_extras", 4, List.of("absolute", "supreme", "cosmic", "infinite"));
        return Map.copyOf(tiers);
    }

    private static void addTiers(Map<ResourceLocation, StorageTier> tiers, String namespace, int first, List<String> names) {
        for (int index = 0; index < names.size(); index++) {
            for (Kind kind : Kind.values()) {
                var id = ResourceLocation.fromNamespaceAndPath(namespace, names.get(index) + "_" + kind.suffix);
                tiers.put(id, new StorageTier(kind, namespace, first + index));
            }
        }
    }

    private NativeStorageHolding() {
    }

    public static boolean supports(Item item) {
        return kind(item) != null;
    }

    public static boolean supportsEnergyCube(Item item) {
        return item instanceof CubeItem && kind(item) == Kind.ENERGY;
    }

    @Nullable
    public static Kind kind(Item item) {
        if (!(item instanceof StorageItem)) return null;
        var tier = TIERS.get(BuiltInRegistries.ITEM.getKey(item));
        return tier == null ? null : tier.kind();
    }

    @Nullable
    public static Kind kind(BlockEntity tile) {
        return tile instanceof TileEntityMekanism ? kind(tile.getBlockState().getBlock().asItem()) : null;
    }

    public static boolean isTank(Item item) {
        var kind = kind(item);
        return kind == Kind.FLUID || kind == Kind.CHEMICAL;
    }

    public static boolean hasContentCapacity(Item item) {
        var kind = kind(item);
        return kind == Kind.FLUID || kind == Kind.CHEMICAL || kind == Kind.BIN;
    }

    @Nullable
    public static Kind creativeStorageKind(Item item) {
        if (item instanceof ItemBlockBin bin && bin.getTier() == BinTier.CREATIVE) return Kind.BIN;
        return creativeTankKind(item);
    }

    @Nullable
    public static Kind creativeTankKind(Item item) {
        if (item instanceof ItemBlockFluidTank fluid && fluid.getTier() == FluidTankTier.CREATIVE) return Kind.FLUID;
        if (item instanceof ItemBlockChemicalTank chemical && chemical.getTier() == ChemicalTankTier.CREATIVE) return Kind.CHEMICAL;
        return null;
    }

    public static boolean supports(BlockEntity tile) {
        return kind(tile) != null;
    }

    public static ItemEnchantments enchantments(BlockEntity tile) {
        return tile.components().getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
    }

    public static void applyEnchantments(BlockEntity tile, ItemEnchantments enchantments) {
        tile.setComponents(DataComponentMap.builder().addAll(tile.components())
                .set(DataComponents.ENCHANTMENTS, enchantments).build());
        tile.setChanged();
    }

    public static ItemStack upgradeInput(CraftingInput input, ItemStack output) {
        if (output.getCount() != 1 || !supports(output.getItem())) {
            return ItemStack.EMPTY;
        }
        ItemStack source = ItemStack.EMPTY;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack candidate = input.getItem(slot);
            if (supports(candidate.getItem()) && isLowerTier(candidate.getItem(), output.getItem())) {
                if (!source.isEmpty()) {
                    return ItemStack.EMPTY;
                }
                source = candidate;
            }
        }
        return source;
    }

    private static boolean isLowerTier(Item source, Item output) {
        var from = TIERS.get(BuiltInRegistries.ITEM.getKey(source));
        var to = TIERS.get(BuiltInRegistries.ITEM.getKey(output));
        return from.kind() == to.kind() && from.index() < to.index()
                && (from.namespace().equals(to.namespace()) || from.namespace().equals("mekanism")
                && (from.index() == 3 || to.namespace().equals("evolvedmekanism")));
    }

    public interface FluidCapacityTracker {
        void trackHoldingCapacity(MekanismContainer container);
    }

    public interface StorageItem {
    }

    public interface CubeItem extends StorageItem {
    }
}
