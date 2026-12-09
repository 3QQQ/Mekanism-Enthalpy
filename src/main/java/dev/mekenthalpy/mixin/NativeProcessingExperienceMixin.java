package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeProcessingExperience;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TileEntityMekanism.class, remap = false)
abstract class NativeProcessingExperienceMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void mekenthalpy$addProcessingExperience(Holder<Block> block, BlockPos pos, BlockState state, CallbackInfo callback) {
        var tile = (TileEntityMekanism) (Object) this;
        if (MekanismMachineSupport.isNativeSmelting(tile) || MekanismMachineSupport.isNativeSawing(tile)) {
            tile.addComponent(new NativeProcessingExperience(tile));
        }
    }
}
