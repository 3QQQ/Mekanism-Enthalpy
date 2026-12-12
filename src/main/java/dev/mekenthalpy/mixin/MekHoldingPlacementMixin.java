package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import mekanism.common.block.BlockMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockMekanism.class, remap = false)
abstract class MekHoldingPlacementMixin {
    @Inject(method = {"setPlacedBy", "m_6402_"}, at = @At("HEAD"))
    private void mekenthalpy$applyBeforeContents(Level level, BlockPos pos, BlockState state, LivingEntity owner, ItemStack stack,
                                                 CallbackInfo callback) {
        int holding = HoldingSupport.deviceLevel(stack);
        if (holding > 0) {
            HoldingSupport.place(level.getBlockEntity(pos), holding);
        }
    }

    @Inject(method = "getCloneItemStack", at = @At("RETURN"))
    private void mekenthalpy$copyHolding(BlockState state, HitResult hit, BlockGetter world, BlockPos pos, Player player,
                                         CallbackInfoReturnable<ItemStack> callback) {
        HoldingSupport.restore(callback.getReturnValue(), HoldingSupport.level(world.getBlockEntity(pos)));
    }
}
