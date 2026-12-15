package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.MeSingleMachine;
import mekanism.common.tile.machine.TileEntityFormulaicAssemblicator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = TileEntityFormulaicAssemblicator.class, remap = false)
abstract class MeAssemblyTimingMixin {
    // The assemblicator reads the field directly when crafting and uses a getter for menu sync.
    @ModifyExpressionValue(method = {"onUpdateServer", "getTicksRequired"}, at = @At(value = "FIELD",
            target = "Lmekanism/common/tile/machine/TileEntityFormulaicAssemblicator;ticksRequired:I"))
    private int mekenthalpy$assemblyDuration(int ticks) {
        return MeSingleMachine.assemblyTicks((TileEntityFormulaicAssemblicator) (Object) this, ticks);
    }
}
