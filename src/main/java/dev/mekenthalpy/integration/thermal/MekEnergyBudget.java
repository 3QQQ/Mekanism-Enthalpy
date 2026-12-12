package dev.mekenthalpy.integration.thermal;

import java.math.BigInteger;
import mekanism.api.math.FloatingLong;

/** Exact affordable operations in MEK 10.4's unsigned whole and four-place fractional units. */
public final class MekEnergyBudget {
    private static final int SCALE = 10_000;
    private static final long LIMIT = (Long.MAX_VALUE - SCALE + 1) / SCALE;

    private MekEnergyBudget() {
    }

    public interface Owner {
        MachineParts mekenthalpy$machineParts();
    }

    public static int available(FloatingLong stored, FloatingLong cost) {
        if (cost.isZero()) {
            return Integer.MAX_VALUE;
        }
        if (stored.smallerThan(cost)) {
            return 0;
        }
        if (stored.getValue() >= 0 && stored.getValue() <= LIMIT) {
            long units = stored.getValue() * SCALE + stored.getDecimal();
            long perOperation = cost.getValue() * SCALE + cost.getDecimal();
            return (int) Math.min(Integer.MAX_VALUE, units / perOperation);
        }
        return units(stored).divide(units(cost)).min(BigInteger.valueOf(Integer.MAX_VALUE)).intValue();
    }

    private static BigInteger units(FloatingLong amount) {
        return new BigInteger(Long.toUnsignedString(amount.getValue())).multiply(BigInteger.valueOf(SCALE))
                .add(BigInteger.valueOf(amount.getDecimal()));
    }
}
