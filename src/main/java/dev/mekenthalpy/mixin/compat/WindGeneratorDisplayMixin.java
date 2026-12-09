package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntityWindGenerator", "com.jerry.meklg.common.tile.generator.TileEntityLargeWindGenerator"}, remap = false)
abstract class WindGeneratorDisplayMixin implements NativeGenerator.Wind {
    @Unique private long mekenthalpy$clientProduction = -1;

    @Inject(method = "addContainerTrackers", at = @At("TAIL"))
    private void mekenthalpy$trackThrottledProduction(MekanismContainer menu, CallbackInfo callback) {
        menu.track(SyncableLong.create(this::mekenthalpy$throttledProduction, value -> mekenthalpy$clientProduction = value));
    }

    @Override
    public long mekenthalpy$displayWindProduction(long nominal) {
        return mekenthalpy$clientProduction < 0 ? nominal : mekenthalpy$clientProduction;
    }

    @ModifyReturnValue(method = "getProductionRate", at = @At("RETURN"))
    private long mekenthalpy$reportProduction(long nominal) {
        long actual = mekenthalpy$throttledProduction();
        return actual < 0 ? nominal : actual;
    }

    @Unique
    private long mekenthalpy$throttledProduction() {
        var tile = (TileEntityMekanism) (Object) this;
        if (tile.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !tile.isRemoved()
                && MachineUpgrades.hasInstalledParts(tile) && MachineUpgrades.stats(tile).throttleMinimumRate().isPresent()) {
            return ((NativeGenerator.Renewable) tile).mekenthalpy$lastProduction();
        }
        return -1;
    }
}
