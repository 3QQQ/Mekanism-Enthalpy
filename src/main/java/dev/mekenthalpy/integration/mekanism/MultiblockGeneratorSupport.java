package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.upgrade.MultiblockUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.lib.multiblock.IMultiblock;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** Connects a native panel to the same formed data as the rest of its structure. */
public final class MultiblockGeneratorSupport {
    private static final TagKey<Block> PARTS = TagKey.create(Registries.BLOCK, ResourceLocation.parse("mekenthalpy:multiblock_generators"));
    private static final TagKey<Block> FUSION_PORTS = TagKey.create(Registries.BLOCK, ResourceLocation.parse("mekenthalpy:fusion_panel_ports"));

    private MultiblockGeneratorSupport() {
    }

    public static boolean isPart(BlockEntity tile) {
        return tile instanceof IMultiblock<?> && tile.getBlockState().is(PARTS);
    }

    @Nullable
    public static MultiblockData formed(BlockEntity tile) {
        if (tile instanceof IMultiblock<?> part && tile.getBlockState().is(PARTS)) {
            MultiblockData data = part.getMultiblock();
            if (data instanceof Generator && data.isFormed()) {
                return data;
            }
        }
        return null;
    }

    public static boolean ready(BlockEntity tile) {
        var data = formed(tile);
        return data != null && data.inventoryID != null;
    }

    public static boolean isFormedFusionPort(BlockEntity tile) {
        return tile != null && tile.getBlockState().is(FUSION_PORTS) && formed(tile) instanceof Heat;
    }

    public static boolean connectsToController(BlockEntity port, TileEntityMekanism controller) {
        return isFormedFusionPort(port) && formed(port) == formed(controller) && ruleHost(port) == controller;
    }

    public static BlockEntity ruleHost(BlockEntity tile) {
        var data = formed(tile);
        return data == null ? tile : ((MultiblockUpgrades.LiveCarrier) data).mekenthalpy$formationHost();
    }

    public static void bindRuleHost(MultiblockData data) {
        var carrier = (MultiblockUpgrades.LiveCarrier) data;
        var level = data.getLevel();
        if (level == null) return;
        // Fusion-family validators place their controller in the center of the top face.
        var min = data.getMinPos();
        var max = data.getMaxPos();
        var position = data instanceof Heat ? new BlockPos(min.getX() + (max.getX() - min.getX()) / 2,
                max.getY(), min.getZ() + (max.getZ() - min.getZ()) / 2) : min;
        var candidate = level.getBlockEntity(position);
        if (candidate != null && isPart(candidate) && (!(data instanceof Heat)
                || BuiltInRegistries.BLOCK.getKey(candidate.getBlockState().getBlock()).getPath().endsWith("_controller"))) {
            carrier.mekenthalpy$setFormationHost(candidate);
        }
    }

    public static <DATA extends MultiblockData> void syncParts(IMultiblock<DATA> tile) {
        DATA data = tile.getMultiblock();
        data.markDirty();
        tile.getManager().handleDirtyMultiblock(data);
    }

    public interface Generator {
    }

    public interface Power extends Generator {
    }

    public interface Heat extends Power {
    }
}
