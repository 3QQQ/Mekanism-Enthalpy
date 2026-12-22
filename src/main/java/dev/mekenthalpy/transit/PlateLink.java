package dev.mekenthalpy.transit;

import dev.mekenthalpy.transit.Transit.Device;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;

final class PlateLink extends Item {
    PlateLink() { super(new Properties().stacksTo(1)); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof TransitTile tile)
              || tile.device != Device.REDSTONE && tile.device != Device.TELEPORT && tile.device != Device.RELAY) return InteractionResult.PASS;
        if (!(ctx.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        if (!tile.canConfigure(player)) return InteractionResult.FAIL;
        var stack = ctx.getItemInHand();
        var saved = stack.get(Transit.STATE.get());
        if (saved == null || player.isShiftKeyDown()) {
            stack.set(Transit.STATE.get(), CustomData.of(tile.address()));
            player.displayClientMessage(Transit.text("recorded", tile.location()), true);
        } else if (tile.bind(player, saved.copyTag())) {
            stack.remove(Transit.STATE.get());
            player.displayClientMessage(Transit.text("bound"), true);
        } else {
            player.displayClientMessage(Transit.text("bad_link"), true);
            return InteractionResult.FAIL;
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Transit.text("pair"));
        var data = stack.get(Transit.STATE.get());
        if (data != null) lines.add(Transit.text("recorded", TransitTile.location(data.copyTag())));
    }
}
