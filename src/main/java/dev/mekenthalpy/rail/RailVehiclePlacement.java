package dev.mekenthalpy.rail;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.DispenserBlock;

public final class RailVehiclePlacement {
    private RailVehiclePlacement() {
    }

    public static InteractionResult place(UseOnContext context, BiFunction<Level, ItemStack, ? extends AbstractMinecart> factory) {
        var world = context.getLevel();
        var pos = context.getClickedPos();
        var block = world.getBlockState(pos);
        if (!block.is(BlockTags.RAILS) || !(block.getBlock() instanceof BaseRailBlock)) {
            return InteractionResult.PASS;
        }
        if (!world.isClientSide) {
            var player = context.getPlayer();
            var stack = context.getItemInHand();
            if (player != null && (!world.mayInteract(player, pos) || !player.mayUseItemAt(pos, context.getClickedFace(), stack))) {
                return InteractionResult.FAIL;
            }
            if (!spawn(world, pos, stack, factory)) {
                return InteractionResult.FAIL;
            }
            stack.consume(1, player);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }

    public static void registerDispenser(Item item, BiFunction<Level, ItemStack, ? extends AbstractMinecart> factory) {
        DispenserBlock.registerBehavior(item, new DefaultDispenseItemBehavior() {
            @Override
            protected ItemStack execute(BlockSource source, ItemStack stack) {
                var world = source.level();
                var next = source.pos().relative(source.state().getValue(DispenserBlock.FACING));
                var track = world.isEmptyBlock(next) ? next.below() : next;
                if (spawn(world, track, stack, factory)) {
                    stack.shrink(1);
                    return stack;
                }
                return super.execute(source, stack);
            }
        });
    }

    private static boolean spawn(Level world, BlockPos pos, ItemStack stack, BiFunction<Level, ItemStack, ? extends AbstractMinecart> factory) {
        var state = world.getBlockState(pos);
        if (!state.is(BlockTags.RAILS) || !(state.getBlock() instanceof BaseRailBlock rail)) {
            return false;
        }
        var cart = factory.apply(world, stack);
        if (cart == null) {
            return false;
        }
        double rise = rail.getRailDirection(state, world, pos, null).isAscending() ? .5 : 0;
        cart.setPos(pos.getX() + .5, pos.getY() + .0625 + rise, pos.getZ() + .5);
        return world.addFreshEntity(cart);
    }
}
