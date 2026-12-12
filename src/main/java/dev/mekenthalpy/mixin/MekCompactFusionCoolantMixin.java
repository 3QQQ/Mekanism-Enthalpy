package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.fluid.IExtendedFluidTank;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "com.nanaios.CompactMekanismMachinesPlus.common.tile.TileEntityCompactFusionReactor", remap = false)
abstract class MekCompactFusionCoolantMixin implements MekComponentHost.CompactFusionCoolant {
    @Shadow public IExtendedFluidTank waterTank;
    @Shadow public IGasTank steamTank;

    @Override
    public IExtendedFluidTank mekenthalpy$water() {
        return waterTank;
    }

    @Override
    public IGasTank mekenthalpy$steam() {
        return steamTank;
    }
}

