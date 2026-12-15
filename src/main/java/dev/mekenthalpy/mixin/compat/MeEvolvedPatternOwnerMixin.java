package dev.mekenthalpy.mixin.compat;

import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Mek Energistics 3.0.7 also treats its dedicated Evolved machines as ordinary machines with
 * the optional ME upgrade. A second inventory then reads the same pattern list on chunk load.
 */
@Pseudo
@Mixin(targets = "com.beipuo.mekenergistics.upgrade.EvolvedRecipeUpgradeProfiles", remap = false)
abstract class MeEvolvedPatternOwnerMixin {
    @Inject(method = "forTile", at = @At("HEAD"), cancellable = true, require = 0)
    private static void mekenthalpy$keepDedicatedProvider(TileEntityMekanism tile, CallbackInfoReturnable<Object> cir) {
        // This lookup also runs during construction. The inherited block holder can still refer to the base machine.
        if (tile != null && tile.getClass().getName().startsWith("com.beipuo.mekenergistics.blockentity.compat.eme.machine.")) {
            cir.setReturnValue(null);
        }
    }
}
