package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekStructureParts;
import java.util.List;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "mekanism.generators.common.content.fission.FissionReactorMultiblockData", remap = false)
abstract class MekFissionHoldingMixin implements MekStructureParts.CoolantTanks {
    @Shadow public VariableCapacityFluidTank fluidCoolantTank;
    @Shadow public IGasTank gasCoolantTank;
    @Shadow public IGasTank heatedCoolantTank;

    @Override
    public VariableCapacityFluidTank mekenthalpy$waterCoolant() {
        return fluidCoolantTank;
    }

    @Override
    public List<IGasTank> mekenthalpy$gasCoolants() {
        return List.of(gasCoolantTank, heatedCoolantTank);
    }
}

