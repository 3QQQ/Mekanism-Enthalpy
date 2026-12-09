package dev.mekenthalpy.integration.mekanism;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.mixin.StorageUpgradeAccessor;
import java.util.function.Supplier;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.content.blocktype.BlockType;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

public final class AddonStorageUpgrades {
    private AddonStorageUpgrades() {
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        if (!ModList.get().isLoaded("evolvedmekanism")) return;
        event.enqueueWork(() -> {
            for (String family : java.util.List.of("solar_generator", "lunar_generator", "wind_generator")) {
                removeMissingTarget("multiversal_" + family);
                removeMissingTarget("creative_" + family);
            }
            removeMissingTarget("multiversal_bin");
            removeMissingTarget("multiversal_fluid_tank");
            removeMissingTarget("multiversal_chemical_tank");
            if (ModList.get().isLoaded("mekanism_extras")) {
                restoreAbsoluteUpgrade(MekanismBlocks.ULTIMATE_BIN.get(), "ABSOLUTE_BIN", "absolute_bin");
                restoreAbsoluteUpgrade(MekanismBlocks.ULTIMATE_ENERGY_CUBE.get(), "ABSOLUTE_ENERGY_CUBE", "absolute_energy_cube");
                restoreAbsoluteUpgrade(MekanismBlocks.ULTIMATE_FLUID_TANK.get(), "ABSOLUTE_FLUID_TANK", "absolute_fluid_tank");
                restoreAbsoluteUpgrade(MekanismBlocks.ULTIMATE_CHEMICAL_TANK.get(), "ABSOLUTE_CHEMICAL_TANK", "absolute_chemical_tank");
            }
        });
    }

    private static void removeMissingTarget(String path) {
        // Terminal tanks have a null supplier; terminal generators supply a null registry object.
        BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("evolvedmekanism", path)).ifPresent(block -> {
            var type = BlockType.get(block);
            var upgrade = type.get(AttributeUpgradeable.class);
            if (upgrade instanceof StorageUpgradeAccessor accessor && upgrade.getClass() == AttributeUpgradeable.class
                    && (accessor.mekenthalpy$upgradeDestination() == null || accessor.mekenthalpy$upgradeDestination().get() == null)) {
                type.remove(AttributeUpgradeable.class);
                LogUtils.getLogger().info("Removed the missing installer destination on Evolved Mekanism's {}", path);
            }
        });
    }

    private static void restoreAbsoluteUpgrade(Block source, String field, String path) {
        // Evolved can return its storage type at HEAD, before Extras attaches its separate route at RETURN.
        var type = BlockType.get(source);
        try {
            var upgrade = Class.forName("com.jerry.mekextras.common.block.attribute.ExtraAttributeUpgradeable").asSubclass(Attribute.class);
            if (type.get(upgrade) != null) {
                return;
            }
            var blocks = Class.forName("com.jerry.mekextras.common.registries.ExtraBlocks");
            var target = (BlockRegistryObject<?, ?>) blocks.getField(field).get(null);
            if (!BuiltInRegistries.BLOCK.getKey(target.get()).equals(ResourceLocation.fromNamespaceAndPath("mekanism_extras", path))) {
                return;
            }
            Supplier<BlockRegistryObject<?, ?>> destination = () -> target;
            type.add(upgrade.getConstructor(Supplier.class).newInstance(destination));
            LogUtils.getLogger().info("Restored the Extras installer route to {} alongside Evolved Mekanism", path);
        } catch (ReflectiveOperationException | ClassCastException e) {
            LogUtils.getLogger().warn("Could not resolve the Extras upgrade attribute for {}", path, e);
        }
    }
}
