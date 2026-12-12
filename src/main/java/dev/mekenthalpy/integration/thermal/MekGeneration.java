package dev.mekenthalpy.integration.thermal;

import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.IBoundingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The generator hooks are optional. Only expose a specialization on a host that actually implements it. */
public record MekGeneration(boolean output, int recovery, boolean efficient, boolean fasterBurn, boolean renewable,
                            boolean throttle, boolean moonlight) {
    public interface Host {}
    public interface Bio {}
    public interface Wind {}
    public interface Solar {}
    public interface Lunar {}
    public interface Gas {}
    public interface Heat {}

    public static final MekGeneration NONE = new MekGeneration(false, 0, false, false, false, false, false);

    static boolean supports(BlockEntity tile, MekThermalPart part) {
        if (!(tile instanceof Host)) {
            return false;
        }
        return switch (part) {
            case EXPORT -> true;
            case FUEL_RECOVERY -> tile instanceof Bio;
            case GAS_BURN -> tile instanceof Gas;
            case GENERATION_EFFICIENCY -> tile instanceof Heat || tile instanceof Gas;
            case RENEWABLE, THROTTLE -> tile instanceof Wind || tile instanceof Solar;
            case MOONLIGHT -> tile instanceof Solar && !(tile instanceof Lunar);
            default -> false;
        };
    }

    public static MekGeneration of(TileEntityMekanism tile) {
        var parts = MachineParts.get(tile);
        return parts == null ? NONE : parts.generation();
    }

    public FloatingLong bio(FloatingLong amount) {
        return recovery == 0 ? amount : amount.multiply(Math.pow(1.1, recovery));
    }

    public FloatingLong renewablePower(TileEntityMekanism tile, FloatingLong amount) {
        if (renewable) {
            amount = amount.multiply(1.25);
        }
        if (!throttle || amount.isZero()) {
            return amount;
        }
        var buffer = tile.getEnergyContainers(null).get(0);
        var room = buffer.getNeeded();
        if (room.isZero() || buffer.getMaxEnergy().isZero()) {
            return FloatingLong.ZERO;
        }
        double fraction = Math.min(1, room.divideToLevel(buffer.getMaxEnergy()));
        return amount.multiply(fraction).max(FloatingLong.ONE).min(room).min(amount);
    }

    public double moonlightFraction(TileEntityMekanism tile) {
        var level = tile.getLevel();
        if (!moonlight || level == null || !level.dimensionType().hasSkyLight()) {
            return 0;
        }
        long time = Math.floorMod(level.dimensionType().fixedTime().orElseGet(level::getDayTime), 24_000);
        if (time < 13_000 || time >= 23_000) {
            return 0;
        }
        boolean advanced = tile instanceof IBoundingBlock;
        BlockPos center = advanced ? tile.getBlockPos().above(2) : tile.getBlockPos();
        int radius = advanced ? 1 : 0;
        int total = advanced ? 9 : 1;
        int exposed = 0;
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                var pos = center.offset(x, 0, z);
                if (level.getFluidState(pos).isEmpty() && level.canSeeSky(pos)
                        && level.getBlockState(pos.above()).getLightBlock(level, pos.above()) == 0) {
                    exposed++;
                }
            }
        }
        if (exposed * 2 <= total) {
            return 0;
        }
        boolean wet = (level.isRaining() || level.isThundering())
                && level.getBiome(center).value().getPrecipitationAt(center) != Biome.Precipitation.NONE;
        return (wet ? 0.05 : 0.25) * exposed / total;
    }
}
