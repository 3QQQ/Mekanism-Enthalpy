package dev.mekenthalpy.integration.mekanism;

import java.util.List;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeHasBounding;
import mekanism.common.tile.TileEntityBoundingBlock;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

/** Evolved's tiered wind generators return no upgrade data, and the panel generators return an empty record. */
public record GeneratorUpgradeData(@Nullable IUpgradeData original, CompoundTag saved) implements IUpgradeData {
    private static final List<String> FAMILIES = List.of("_wind_generator", "_solar_generator", "_lunar_generator");

    @Nullable
    private static String family(BlockState state) {
        var id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id != null && id.getNamespace().equals("evolvedmekanism")) {
            for (String suffix : FAMILIES) {
                if (id.getPath().endsWith(suffix)) {
                    return suffix;
                }
            }
        }
        return null;
    }

    public static boolean incomplete(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (family(state) == null) {
            return false;
        }
        var bounds = Attribute.get(state, AttributeHasBounding.class);
        return bounds == null || !bounds.getPositions(pos, state).allMatch(part -> level.isLoaded(part)
                && level.getBlockEntity(part) instanceof TileEntityBoundingBlock link
                && link.hasReceivedCoords() && pos.equals(link.getMainPos()));
    }

    public static boolean keepBounds(BlockState oldState, BlockState newState, BlockPos pos) {
        if (oldState.is(newState.getBlock())) {
            return false;
        }
        String key = family(oldState);
        if (key == null || !key.equals(family(newState))) {
            return false;
        }
        var oldBounds = Attribute.get(oldState, AttributeHasBounding.class);
        var newBounds = Attribute.get(newState, AttributeHasBounding.class);
        return oldBounds != null && newBounds != null
                && oldBounds.getPositions(pos, oldState).toList().equals(newBounds.getPositions(pos, newState).toList());
    }

    @Nullable
    public static IUpgradeData capture(TileEntityMekanism tile, @Nullable IUpgradeData nativeData) {
        if (family(tile.getBlockState()) == null) {
            return nativeData;
        }
        // Keep MEK's own components, slots, charge, name and redstone state. Forge capabilities are
        // specific to the target block. Thermal parts are already transferred before restoring energy.
        var data = tile.saveWithoutMetadata();
        data.remove("ForgeCaps");
        data.remove("ForgeData");
        return new GeneratorUpgradeData(nativeData, data);
    }

    public void restore(TileEntityMekanism tile) {
        if (original != null) {
            tile.parseUpgradeData(original);
        }
        tile.load(saved);
    }
}
