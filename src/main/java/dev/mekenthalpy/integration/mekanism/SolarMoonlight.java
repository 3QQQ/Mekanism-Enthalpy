package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.math.BigDecimal;
import java.math.RoundingMode;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

public final class SolarMoonlight {
    private SolarMoonlight() {
    }

    public static long generation(TileEntityMekanism tile, long nominalGeneration, boolean advanced) {
        var level = tile.getLevel();
        long dayTime = Math.floorMod(level.dimensionType().fixedTime().orElseGet(level::getDayTime), 24_000L);
        if (dayTime < 13_000 || dayTime >= 23_000 || !level.dimensionType().hasSkyLight()
                || !MachineUpgrades.hasInstalledParts(tile)) {
            return 0;
        }
        var multiplier = MachineUpgrades.stats(tile).moonlightGenerationMultiplier();
        if (multiplier.signum() == 0) {
            return 0;
        }
        BlockPos center = advanced ? tile.getBlockPos().above(2) : tile.getBlockPos();
        int total = advanced ? 9 : 1;
        int exposed = advanced ? exposedAdvancedPanels(level, center) : level.canSeeSky(center) ? 1 : 0;
        if (exposed * 2 <= total) {
            return 0;
        }
        if ((level.isRaining() || level.isThundering())
                && level.getBiome(center).value().getPrecipitationAt(center) != Biome.Precipitation.NONE) {
            multiplier = multiplier.multiply(BigDecimal.valueOf(0.2));
        }
        return BigDecimal.valueOf(nominalGeneration).multiply(multiplier).multiply(BigDecimal.valueOf(exposed))
                .divide(BigDecimal.valueOf(total), 0, RoundingMode.DOWN).longValueExact();
    }

    private static int exposedAdvancedPanels(Level level, BlockPos center) {
        var sample = new BlockPos.MutableBlockPos();
        int exposed = 0;
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                sample.set(center.getX() + x, center.getY(), center.getZ() + z);
                if (level.getFluidState(sample).isEmpty()) {
                    if (level.canSeeSky(sample)) {
                        exposed++;
                    }
                } else {
                    sample.move(Direction.UP);
                    var above = level.getBlockState(sample);
                    if (level.canSeeSky(sample) && !above.liquid() && above.getLightBlock(level, sample) == 0) {
                        exposed++;
                    }
                }
            }
        }
        return exposed;
    }
}
