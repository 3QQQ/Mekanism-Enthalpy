package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.math.BigDecimal;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import mekanism.common.util.MekanismUtils;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = {TileEntityProgressMachine.class, TileEntityFactory.class}, remap = false)
abstract class NativeProcessingSpeedMixin {
    @ModifyReturnValue(method = "getTicksRequired", at = @At("RETURN"))
    private int mekenthalpy$applyProcessingBoost(int nativeTicks) {
        var tile = (TileEntityMekanism) (Object) this;
        if (mekenthalpy$hasProcessingParts(tile)) {
            return MachineUpgrades.stats(tile).processingTicks(nativeTicks);
        }
        // The stock Mekanism menu already synchronizes the effective duration to the client.
        return nativeTicks;
    }

    @ModifyReturnValue(method = "getOperationsPerTick", at = @At("RETURN"))
    private int mekenthalpy$applyProcessingOperations(int nativeOperations) {
        var tile = (TileEntityMekanism) (Object) this;
        if (!mekenthalpy$hasProcessingParts(tile)) {
            return nativeOperations;
        }
        var stats = MachineUpgrades.stats(tile);
        if (stats.processingBoost().time().compareTo(BigDecimal.ONE) == 0) {
            return nativeOperations;
        }
        int baseTicks = MekanismMachineSupport.nativeProcessingBaseTicks(tile);
        double nativeTicks = MekanismUtils.getTicksD(tile, baseTicks);
        return stats.processingOperations(nativeTicks, nativeOperations);
    }

    private static boolean mekenthalpy$hasProcessingParts(TileEntityMekanism tile) {
        return tile.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !tile.isRemoved()
                && (MachineUpgrades.hasInstalledParts(tile) || MachineUpgrades.carriesProcessingProfile(tile));
    }
}
