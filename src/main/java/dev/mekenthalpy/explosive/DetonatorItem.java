package dev.mekenthalpy.explosive;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class DetonatorItem extends Item {
    private static final int RANGE = 96;

    DetonatorItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var player = context.getPlayer();
        var pos = context.getClickedPos();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (player.isShiftKeyDown()) {
            return fire(world, player, context.getItemInHand());
        }
        if (!(world.getBlockState(pos).getBlock() instanceof PayloadBlock) || !world.mayInteract(player, pos)) {
            return InteractionResult.PASS;
        }
        if (!world.isClientSide) {
            var stack = context.getItemInHand();
            var positions = new ArrayList<>(targets(stack).locations());
            var linked = GlobalPos.of(world.dimension(), pos);
            if (!positions.remove(linked)) {
                if (positions.size() >= RemoteTargets.CAPACITY) {
                    player.displayClientMessage(Component.translatable("message.mekenthalpy.detonator.full"), true);
                    return InteractionResult.FAIL;
                }
                positions.add(linked);
            }
            save(stack, positions);
            player.displayClientMessage(Component.translatable("tooltip.mekenthalpy.detonator", positions.size()), true);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }
        return new InteractionResultHolder<>(fire(world, player, stack), stack);
    }

    private InteractionResult fire(Level world, Player player, ItemStack stack) {
        var linked = targets(stack).locations();
        if (linked.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (world instanceof ServerLevel server) {
            List<GlobalPos> remaining = new ArrayList<>();
            int activated = 0;
            for (var target : linked) {
                var pos = target.pos();
                if (!target.dimension().equals(world.dimension()) || !world.isLoaded(pos)
                        || !pos.closerThan(player.blockPosition(), RANGE) || !world.mayInteract(player, pos)) {
                    remaining.add(target);
                } else if (world.getBlockState(pos).getBlock() instanceof PayloadBlock charge) {
                    if (charge.prime(server, pos, player, 25)) {
                        world.removeBlock(pos, false);
                        activated++;
                    } else {
                        remaining.add(target);
                    }
                }
            }
            save(stack, remaining);
            player.displayClientMessage(Component.translatable("message.mekenthalpy.detonator.activated", activated), true);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    private static RemoteTargets targets(ItemStack stack) {
        return stack.getOrDefault(EnthalpyExplosives.REMOTE_TARGETS, RemoteTargets.EMPTY);
    }

    private static void save(ItemStack stack, List<GlobalPos> positions) {
        if (positions.isEmpty()) {
            stack.remove(EnthalpyExplosives.REMOTE_TARGETS);
        } else {
            stack.set(EnthalpyExplosives.REMOTE_TARGETS, new RemoteTargets(positions));
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.detonator", targets(stack).locations().size()));
    }
}
