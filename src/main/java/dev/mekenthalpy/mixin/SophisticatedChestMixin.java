package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.properties.WoodType;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlock", remap = false)
abstract class SophisticatedChestMixin {
    @Inject(method = "candidatePartnerFacing", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$matchingLevels(BlockPlaceContext context, Direction side, int slots, int upgrades, WoodType wood,
                                            boolean packed, CallbackInfoReturnable<Direction> callback) {
        if (callback.getReturnValue() != null && HoldingSupport.level(context.getItemInHand())
                != HoldingSupport.level(context.getLevel().getBlockEntity(context.getClickedPos().relative(side)))) {
            callback.setReturnValue(null);
        }
    }
}
