package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.GeneratorUpgradeData;
import mekanism.common.block.attribute.AttributeHasBounding;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AttributeHasBounding.class, remap = false)
abstract class MekGeneratorBoundingMixin {
    // The new base is already in the world when onRemove runs. Removing a linked bounding
    // block here would recursively delete the new generator. Links resolve the base by position.
    @Inject(method = "removeBoundingBlocks", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$keepGeneratorLinks(Level level, BlockPos pos, BlockState oldState, CallbackInfo callback) {
        if (GeneratorUpgradeData.keepBounds(oldState, level.getBlockState(pos), pos)) {
            callback.cancel();
        }
    }
}
