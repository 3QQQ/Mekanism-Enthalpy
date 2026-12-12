package dev.mekenthalpy.integration.mekanism;

import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** One native generator's portable state, kept only while the tier installer replaces its block. */
public record GeneratorUpgradeData(@Nullable IUpgradeData original, ItemStack carried) implements IUpgradeData {
    public static boolean handles(TileEntityMekanism tile) {
        return tile instanceof NativeGenerator.Renewable && isTieredFamily(tile.getBlockState());
    }

    public static boolean isTieredFamily(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return isAdvancedSolar(id) || (id.getNamespace().equals("evolvedmekanism") || id.getNamespace().equals("mekanismgenerators"))
                && (id.getPath().endsWith("solar_generator") || id.getPath().endsWith("lunar_generator") || id.getPath().endsWith("wind_generator"));
    }

    public static boolean isAdvancedSolar(ResourceLocation id) {
        return id.getNamespace().equals("mekanismadvancedgenerators")
                && (id.getPath().endsWith("_solar_panel") || id.getPath().startsWith("big_") && id.getPath().endsWith("_solar_generator"));
    }

    public static boolean isCreative(BlockState state) {
        var path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return isTieredFamily(state) && (path.startsWith("creative_") || path.startsWith("big_creative_"));
    }

    public static GeneratorUpgradeData capture(TileEntityMekanism source, @Nullable IUpgradeData original) {
        var stack = new ItemStack(source.getBlockState().getBlock());
        stack.applyComponents(source.collectComponents());
        if (source.getCustomName() != null) stack.set(DataComponents.CUSTOM_NAME, source.getCustomName());
        MekanismMachineSupport.saveToDrop(source, stack);
        return new GeneratorUpgradeData(original, stack);
    }
}
