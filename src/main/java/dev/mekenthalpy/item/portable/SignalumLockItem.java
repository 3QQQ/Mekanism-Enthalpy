package dev.mekenthalpy.item.portable;

import java.util.List;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.api.security.SecurityMode;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

public final class SignalumLockItem extends Item {
    SignalumLockItem() {
        super(new Properties());
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (player == null || player.isSpectator() || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) {
            return InteractionResult.PASS;
        }
        var tile = level.getBlockEntity(pos);
        var security = IBlockSecurityUtils.INSTANCE.securityCapability(level, pos, tile);
        if (security == null || security.getOwnerUUID() != null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        security.setOwnerUUID(player.getUUID());
        if (!player.getUUID().equals(security.getOwnerUUID())) {
            return InteractionResult.FAIL;
        }
        security.setSecurityMode(SecurityMode.PUBLIC);
        if (tile != null) {
            tile.setChanged();
        }
        var state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        stack.consume(1, player);
        player.displayClientMessage(Component.translatable("message.mekenthalpy.signalum_lock.claimed"), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.signalum_lock").withStyle(ChatFormatting.GRAY));
    }
}
