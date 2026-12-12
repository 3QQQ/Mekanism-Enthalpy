package dev.mekenthalpy.integration.thermal;

import mekanism.api.Upgrade;
import mekanism.common.config.MekanismConfig;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;

/** MEK owns the recipe, progress, inventory, active flag and final extraction. This only supplies timing and power. */
public final class MekProcessing {
    public static int operationsLimit() {
        return dev.mekenthalpy.integration.thermal.adaptive.ProcessingReload.operationsLimit();
    }

    private static final String PROFILE = "processing_profile";
    private final TileEntityMekanism tile;
    private Rate configured = Rate.NONE;
    private Rate active = Rate.NONE;

    MekProcessing(TileEntityMekanism tile) {
        this.tile = tile;
    }

    static boolean supports(BlockEntity tile) {
        return tile instanceof TileEntityProgressMachine<?> || tile instanceof TileEntityFactory<?>;
    }

    void configure(int tier, int speed) {
        configured = Rate.of(tier, speed);
    }

    void read(CompoundTag tag) {
        // Pre-1.2 saves may have paid work at the unmodified MEK speed.
        var saved = tag.getCompound(PROFILE);
        active = Rate.of(saved.getInt("tier"), saved.getInt("speed"));
    }

    void write(CompoundTag tag) {
        var rate = current();
        if (rate != Rate.NONE || configured != Rate.NONE) {
            var profile = new CompoundTag();
            profile.putInt("tier", rate.tier());
            profile.putInt("speed", rate.speed());
            tag.put(PROFILE, profile);
        }
    }

    boolean hasPendingWork() {
        return active != Rate.NONE && busy();
    }

    private boolean busy() {
        if (tile instanceof TileEntityProgressMachine<?> single) {
            return single.getOperatingTicks() > 0;
        }
        if (tile instanceof TileEntityFactory<?> factory && factory.progress != null) {
            for (int progress : factory.progress) {
                if (progress > 0) {
                    return true;
                }
            }
        }
        return false;
    }

    private Rate current() {
        // Changing a component in the middle of a run must not finish previously paid work at a new duration.
        if (active != configured && !busy()) {
            active = configured;
        }
        return active;
    }

    public int ticks(int nativeTicks) {
        var rate = current();
        if (rate == Rate.NONE) {
            return nativeTicks;
        }
        return Math.max(1, (int) Math.ceil(Math.max(1, nativeTicks) * rate.cost() / rate.power() - 1E-10));
    }

    public int operations(int nativeOperations) {
        var rate = current();
        if (rate == Rate.NONE || nativeOperations <= 0) {
            return nativeOperations;
        }
        double ticks = unroundedTicks();
        int accelerated = (int) Math.floor(rate.power() / (ticks * rate.cost()) + 1E-10);
        // The host may already provide native batching. Respect any larger native maximum.
        return Math.max(nativeOperations, Math.min(accelerated, operationsLimit()));
    }

    public double power() {
        var rate = current();
        if (rate == Rate.NONE) {
            return 1;
        }
        // A cached recipe debits once per operation. At the one-tick boundary charge only one batch per operation.
        return Math.min(rate.power(), Math.max(1, ((NativeClock) tile).mekenthalpy$nativeDuration()) * rate.cost());
    }

    private double unroundedTicks() {
        var clock = (NativeClock) tile;
        if (clock.mekenthalpy$nativeDuration() > 1) {
            return clock.mekenthalpy$nativeDuration();
        }
        int speed = tile.supportsUpgrades() ? tile.getComponent().getUpgrades(Upgrade.SPEED) : 0;
        return Math.min(1, clock.mekenthalpy$baseDuration()
                * Math.pow(MekanismConfig.general.maxUpgradeMultiplier.get(), -(double) speed / Upgrade.SPEED.getMax()));
    }

    public interface NativeClock {
        int mekenthalpy$nativeDuration();

        default int mekenthalpy$baseDuration() {
            return 200;
        }
    }

    private record Rate(int tier, int speed, double power, double cost) {
        private static final Rate NONE = new Rate(0, 0, 1, 1);

        static Rate of(int tier, int speed) {
            if (tier < 1 || tier > 5 || speed < 0 || speed > 4) {
                return NONE;
            }
            double factor = speed == 0 ? 1 : 2 * Math.pow(2.125, speed - 1);
            return new Rate(tier, speed, (tier + 1) * factor, Math.pow(1.1, speed));
        }
    }
}
