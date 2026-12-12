package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.integration.mekanism.SolarMoonlight;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.IBoundingBlock;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntitySolarGenerator", remap = false)
abstract class SolarGenerationMixin implements NativeGenerator.Solar {
    @Shadow protected abstract long getConfiguredMax();

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "FIELD",
            target = "Lmekanism/generators/common/tile/TileEntitySolarGenerator;seesSun:Z", opcode = Opcodes.GETFIELD))
    private boolean mekenthalpy$allowMoonlight(boolean seesSun, @Share("moonlightFE") LocalLongRef moonlight) {
        var tile = (TileEntityMekanism) (Object) this;
        if (!seesSun && !(tile instanceof NativeGenerator.Lunar)) {
            // Evolved exposes even the single panel to evaporation plants. Only the bounding block changes its sampling area.
            moonlight.set(SolarMoonlight.generation(tile, getConfiguredMax(), tile instanceof IBoundingBlock));
        }
        // Allow the power tick to run while preserving the native daylight flag used by evaporation plants.
        return seesSun || moonlight.get() > 0;
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/generators/common/tile/TileEntitySolarGenerator;getProduction()J"))
    private long mekenthalpy$applySolarOutput(long dayProduction, @Share("moonlightFE") LocalLongRef moonlight) {
        long available = moonlight.get() > 0 ? moonlight.get() : dayProduction;
        var tile = (TileEntityMekanism) (Object) this;
        return available > 0 && !(tile instanceof NativeGenerator.Lunar) && MachineUpgrades.hasInstalledParts(tile)
                ? MachineUpgrades.stats(tile).renewableGeneration(available) : available;
    }
}
