package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity", remap = false)
abstract class MekMagicHostMixin implements MekComponentHost.NativeMagicHost {
}

