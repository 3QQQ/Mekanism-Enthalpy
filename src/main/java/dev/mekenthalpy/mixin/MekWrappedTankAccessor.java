package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.merged.ChemicalTankWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ChemicalTankWrapper.class, remap = false)
interface MekWrappedTankAccessor extends MekComponentHost.WrappedTank {
    @Override
    @Accessor("internal")
    IChemicalTank<?, ?> mekenthalpy$contentsTank();
}

