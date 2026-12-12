package dev.mekenthalpy.integration.mekanism;

import com.mojang.logging.LogUtils;
import dev.mekenthalpy.mixin.MekUpgradeDestination;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.content.blocktype.BlockType;
import mekanism.common.registration.impl.BlockRegistryObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

public final class AddonStorageUpgrades {
    private static final List<String> STORAGE = List.of("energy_cube", "fluid_tank", "chemical_tank", "bin");

    private AddonStorageUpgrades() {
    }

    public static void configure() {
        if (!ModList.get().isLoaded("evolvedmekanism")) {
            return;
        }
        for (String family : STORAGE) {
            var last = type("evolvedmekanism", "multiversal_" + family);
            var upgrade = last == null ? null : last.get(AttributeUpgradeable.class);
            // Evolved supplies a null supplier on its last storage tier. The MEK installer dereferences it.
            if (upgrade instanceof MekUpgradeDestination route && upgrade.getClass() == AttributeUpgradeable.class
                    && route.mekenthalpy$destination() == null) {
                last.remove(AttributeUpgradeable.class);
            }
        }
        if (ModList.get().isLoaded("mekanism_extras")) {
            restoreExtrasRoutes();
        }
    }

    private static BlockType type(String namespace, String path) {
        var block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.fromNamespaceAndPath(namespace, path));
        return BlockType.get(block);
    }

    // Evolved returns the replacement block type before Extras can add its own upgrade attribute.
    // Resolve the optional Forge API only once, after both registries are ready.
    private static void restoreExtrasRoutes() {
        try {
            var attribute = Class.forName("com.jerry.mekanism_extras.common.block.attribute.ExtraAttributeUpgradeable")
                    .asSubclass(Attribute.class);
            var constructor = attribute.getConstructor(Supplier.class);
            var blocks = Class.forName("com.jerry.mekanism_extras.common.registries.ExtraBlocks");
            for (String family : STORAGE) {
                var source = type("mekanism", "ultimate_" + family);
                if (source == null || source.has(attribute)) {
                    continue;
                }
                String path = "absolute_" + family;
                var id = ResourceLocation.fromNamespaceAndPath("mekanism_extras", path);
                if (!ForgeRegistries.BLOCKS.containsKey(id)) {
                    continue;
                }
                try {
                    var target = (BlockRegistryObject<?, ?>) blocks.getField(path.toUpperCase(Locale.ROOT)).get(null);
                    if (target != null && target.getBlock() == ForgeRegistries.BLOCKS.getValue(id)) {
                        Supplier<BlockRegistryObject<?, ?>> destination = () -> target;
                        source.add(constructor.newInstance(destination));
                    }
                } catch (ReflectiveOperationException | ClassCastException e) {
                    LogUtils.getLogger().warn("Unable to restore the Mekanism Extras upgrade to {}", id, e);
                }
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            LogUtils.getLogger().warn("Unable to resolve the Mekanism Extras storage upgrade API", e);
        }
    }
}
