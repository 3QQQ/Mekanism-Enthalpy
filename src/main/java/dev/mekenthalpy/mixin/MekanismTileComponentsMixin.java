package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class MekanismTileComponentsMixin {
    @Inject(method = "applyComponents", at = @At("TAIL"))
    private void mekenthalpy$restoreWhenPlaced(DataComponentMap defaults, DataComponentPatch patch, CallbackInfo callback) {
        if ((BlockEntity) (Object) this instanceof TileEntityMekanism tile && MekanismMachineSupport.supports(tile)) {
            MekanismMachineSupport.restoreFromItem(tile, PatchedDataComponentMap.fromPatch(defaults, patch));
        }
    }
}
