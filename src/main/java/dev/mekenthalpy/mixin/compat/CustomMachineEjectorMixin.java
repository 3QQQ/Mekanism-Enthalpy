package dev.mekenthalpy.mixin.compat;

import java.util.function.Predicate;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.interfaces.ISideConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = {
      "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToChemicalTile",
      "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericFluidToFluidTile"
}, remap = false)
abstract class CustomMachineEjectorMixin {
    // Updated addon constructors that already use the typed setters need no redirection.
    @Redirect(method = "<init>", at = @At(value = "INVOKE",
          target = "Lmekanism/common/tile/component/TileComponentEjector;setCanTankEject(Ljava/util/function/Predicate;)Lmekanism/common/tile/component/TileComponentEjector;"),
          require = 0, expect = 0)
    private TileComponentEjector mekenthalpy$setConverterEjection(TileComponentEjector ejector, Predicate<IChemicalTank> legacyFilter) {
        ejector.setCanChemicalTankEject((role, tank) -> legacyFilter.test(tank));
        var tile = (ISideConfiguration) (Object) this;
        var fluids = tile.getConfig().getConfig(TransmissionType.FLUID);
        if (fluids != null && fluids.getSlotInfo(DataType.OUTPUT) instanceof FluidSlotInfo output) {
            // The old argument is typed to chemicals even on the fluid machine. Its configured output
            // identifies the product tank on both output-only and combined input/output faces.
            return ejector.setCanFluidTankEject((role, tank) -> output.getTanks().contains(tank));
        }
        return ejector;
    }
}
