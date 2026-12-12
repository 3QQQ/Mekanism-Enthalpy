package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekComponentHost;
import mekanism.api.providers.IBlockProvider;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class MekComponentHostMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$bindComponentContainers(IBlockProvider provider, BlockPos pos, BlockState state, CallbackInfo callback) {
        var tile = (TileEntityMekanism) (Object) this;
        var host = MekComponentHost.find(tile);
        if (host != null) {
            host.bindContainers(tile);
        }
    }
}

