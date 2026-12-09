package dev.mekenthalpy.integration.mekanism;

import mekanism.common.MekanismLang;
import mekanism.common.util.UnitDisplayUtils;
import mekanism.common.util.UnitDisplayUtils.EnergyUnit;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

public final class EnthalpyEnergyDisplay {
    private EnthalpyEnergyDisplay() {
    }

    public static Component perTick(long joules) {
        return MekanismLang.GENERIC_PER_TICK.translate(EnergyDisplay.of(joules));
    }

    public static MutableComponent forgeStorage(int stored, int capacity) {
        var unit = EnergyUnit.getConfigured();
        // Both values are exact FE counts. Convert once, without rounding through integral joules.
        double scale = unit == EnergyUnit.FORGE_ENERGY ? 1 : EnergyUnit.FORGE_ENERGY.getConversion();
        return MekanismLang.GENERIC_FRACTION.translate(UnitDisplayUtils.getDisplayShort(stored * scale, unit),
                UnitDisplayUtils.getDisplayShort(capacity * scale, unit));
    }
}
