package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.AddonAdvancedFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {"com.jerry.mekaf.common.tile.factory.base.TileEntityAdvancedFactoryBase",
        "com.jerry.mekextras.common.integration.mekaf.tile.factory.base.TileEntityExtraAdvancedFactoryBase"}, remap = false)
abstract class AddonAdvancedFactoryMixin implements AddonAdvancedFactory {
}
