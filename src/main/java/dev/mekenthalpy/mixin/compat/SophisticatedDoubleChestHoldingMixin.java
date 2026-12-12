package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlock;
import net.p3pp3rf1y.sophisticatedstorage.block.ChestBlockEntity;
import net.p3pp3rf1y.sophisticatedstorage.item.ChestBlockItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.block.ChestBlock", remap = false)
abstract class SophisticatedDoubleChestHoldingMixin {
    @ModifyReturnValue(method = "candidatePartnerFacing", at = @At("RETURN"))
    private Direction mekenthalpy$checkMatchingHolding(Direction facing, BlockPlaceContext context, Direction side) {
        if (facing != null && context.getLevel().getBlockEntity(context.getClickedPos().relative(side)) instanceof ChestBlockEntity neighbor
                && !SophisticatedHolding.sameHoldingLevel(context.getItemInHand(), neighbor)) {
            return null;
        }
        return facing;
    }

    @Inject(method = "setPlacedBy", at = @At("RETURN"))
    private void mekenthalpy$restorePackedDoubleChest(Level level, BlockPos pos, BlockState previous, LivingEntity placer, ItemStack stack, CallbackInfo ci) {
        var enchantments = stack.getEnchantments();
        if (level.isClientSide() || !ChestBlockItem.isDoubleChest(stack) || !Holding.present(enchantments)) {
            return;
        }
        var state = level.getBlockState(pos);
        if (state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && level.getBlockEntity(pos.relative(ChestBlock.getConnectedDirection(state))) instanceof ChestBlockEntity partner) {
            SophisticatedHolding.setEnchantments(partner, enchantments);
        }
    }
}
