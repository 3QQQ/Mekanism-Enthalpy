package dev.mekenthalpy.machine;

import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.LongSupplier;
import java.util.function.ToLongFunction;
import mekanism.common.tile.interfaces.IUpgradeTile;
import net.minecraft.resources.ResourceLocation;

/** Extra rounds reuse the machine's normal checks and settle only fresh one-tick batches. */
final class ProcessingRounds {
    private int round;
    private int limit = 1;
    private ResourceLocation recipe;

    static long process(ToLongFunction<ProcessingRounds> advance) {
        var rounds = new ProcessingRounds();
        long energy = 0;
        for (; rounds.round < rounds.limit; rounds.round++) {
            long paid = advance.applyAsLong(rounds);
            if (paid == 0) {
                break;
            }
            energy += paid;
        }
        return energy;
    }

    boolean permits(IUpgradeTile tile, MachineUpgrades.Stats stats, ResourceLocation match, int baseTicks, int duration, int progress) {
        if (round == 0) {
            if (duration == 1 && progress == 0) {
                recipe = match;
                limit = stats.processingOperations(tile, baseTicks);
            }
            return true;
        }
        return duration == 1 && progress == 0 && match.equals(recipe);
    }

    static void shared(int limit, LongSupplier used, Runnable advance) {
        for (int round = 0; round < limit; round++) {
            long before = used.getAsLong();
            advance.run();
            if (used.getAsLong() == before) {
                break;
            }
        }
    }
}
