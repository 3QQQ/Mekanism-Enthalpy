package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.HoldingSupport;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = {"net.p3pp3rf1y.sophisticatedstorage.block.WoodStorageBlockBase",
        "net.p3pp3rf1y.sophisticatedstorage.block.ShulkerBoxBlock", "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlock"}, remap = false)
abstract class SophisticatedPlacementMixin {
    @Inject(method = {"m_6402_", "setPlacedBy"}, at = @At("HEAD"))
    private void mekenthalpy$place(Level level, BlockPos pos, BlockState state, LivingEntity player, ItemStack stack,
                                   CallbackInfo callback) {
        if (level.getBlockEntity(pos) instanceof HoldingSupport.Storage storage && HoldingSupport.level(stack) > 0) {
            storage.mekenthalpy$holding(HoldingSupport.level(stack));
        }
    }

    @Inject(method = "addDropData", at = @At("TAIL"))
    private void mekenthalpy$drop(ItemStack stack, @Coerce BlockEntity tile, CallbackInfo callback) {
        HoldingSupport.restore(stack, HoldingSupport.level(tile));
    }
}
