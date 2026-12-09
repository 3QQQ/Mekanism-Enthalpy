package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.CustomMachineHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericElectricMachineTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericAdvancedElectricMachineTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericCombinerTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericSawmillTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericItemToChemicalTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToItemTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToChemicalTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericFluidToFluidTile"}, remap = false)
abstract class CustomMachineMixin implements CustomMachineHost {
}
