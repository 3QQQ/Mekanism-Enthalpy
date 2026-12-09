package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.NativeBinStorage;
import mekanism.common.tier.BinTier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(value = BinTier.class, targets = "com.jerry.mekextras.common.tier.BTier", remap = false)
abstract class NativeBinTierMixin implements NativeBinStorage.Tier {
}
