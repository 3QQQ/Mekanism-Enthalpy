package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayDeque;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class InnovationMiningTool extends FieldEquipmentItem {
    public static final int COST = 200;
    private static final ThreadLocal<Boolean> SWEEPING = ThreadLocal.withInitial(() -> false);
    private final boolean drill;

    InnovationMiningTool(boolean drill) {
        super(50_000, 0, "single", drill ? "plane" : "tree");
        this.drill = drill;
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return type == AugmentType.AREA || super.supportsAugment(type);
    }

    private boolean suitable(BlockState state) {
        return drill ? state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                : state.is(BlockTags.MINEABLE_WITH_AXE);
    }

    private static int maximumRange(ItemStack stack) {
        return rating(stack) + areaBonus(stack);
    }

    @Override
    int mode(ItemStack stack) {
        int stored = stack.getOrDefault(InnovationItems.MODE, 0);
        return stored <= maximumRange(stack) ? stored : 1;
    }

    @Override
    int nextMode(ItemStack stack) {
        return (mode(stack) + 1) % (maximumRange(stack) + 1);
    }

    private int selectedRange(ItemStack stack) {
        int mode = mode(stack);
        // Mode 1 was the only area mode in old worlds and still selects the full available range.
        return mode <= 1 ? maximumRange(stack) : mode - 1;
    }

    @Override
    Component modeLabel(ItemStack stack) {
        if (mode(stack) == 0) {
            return super.modeLabel(stack);
        }
        int range = selectedRange(stack);
        return drill ? Component.translatable("mode.mekenthalpy.field.plane_size", 2 * range + 1, 2 * range + 1)
                : Component.translatable("mode.mekenthalpy.field.tree_size", range * 16);
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return remainingEnergy(stack) >= COST && suitable(state) ? (mode(stack) == 0 ? 8F : 5F) : 1F;
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return remainingEnergy(stack) >= COST && suitable(state) && !state.is(rating(stack) == 1
                ? BlockTags.INCORRECT_FOR_IRON_TOOL : BlockTags.INCORRECT_FOR_DIAMOND_TOOL);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility action) {
        return drill ? action == ItemAbilities.PICKAXE_DIG || action == ItemAbilities.SHOVEL_DIG
                : action == ItemAbilities.AXE_DIG || action == ItemAbilities.AXE_STRIP || action == ItemAbilities.AXE_SCRAPE
                    || action == ItemAbilities.AXE_WAX_OFF;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var stack = context.getItemInHand();
        var player = context.getPlayer();
        var world = context.getLevel();
        var pos = context.getClickedPos();
        if (drill || player == null || remainingEnergy(stack) < COST || !world.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) {
            return InteractionResult.PASS;
        }
        var before = world.getBlockState(pos);
        var result = Items.IRON_AXE.useOn(context);
        if (!world.isClientSide && !player.hasInfiniteMaterials() && result.consumesAction()
                && !world.getBlockState(pos).equals(before)) {
            spend(stack, COST);
        }
        return result;
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        return isCorrectToolForDrops(stack, state);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void afterHarvest(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer player) || player.hasInfiniteMaterials()) {
            return;
        }
        var held = player.getMainHandItem();
        if (!(held.getItem() instanceof InnovationMiningTool tool) || event.getTool().getItem() != tool
                || !tool.isCorrectToolForDrops(held, event.getState()) || !tool.spend(held, COST)
                || SWEEPING.get() || event.isCanceled() || tool.mode(held) == 0 || event.getBlockEntity() != null
                || player.isShiftKeyDown()) {
            return;
        }

        var center = event.getPos();
        var world = player.serverLevel();
        if (world.getBlockState(center).equals(event.getState())) {
            return;
        }

        SWEEPING.set(true);
        try {
            if (tool.drill) {
                tool.minePlane(world, player, held, center, event.getState());
            } else if (event.getState().is(BlockTags.LOGS)) {
                tool.cutTree(world, player, held, center, event.getState());
            }
        } finally {
            SWEEPING.remove();
        }
    }

    private void minePlane(ServerLevel world, ServerPlayer player, ItemStack stack, BlockPos center, BlockState origin) {
        var look = player.getLookAngle();
        var axis = Direction.getNearest(look.x, look.y, look.z).getAxis();
        int radius = selectedRange(stack);
        float hardness = origin.getDestroySpeed(world, center);
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                if (remainingEnergy(stack) < COST || player.getMainHandItem() != stack) {
                    return;
                }
                var other = switch (axis) {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                };
                mineNeighbor(world, player, stack, other, hardness);
            }
        }
    }

    private void cutTree(ServerLevel world, ServerPlayer player, ItemStack stack, BlockPos center, BlockState origin) {
        int limit = selectedRange(stack) * 16;
        var pending = new ArrayDeque<BlockPos>();
        var visited = new HashSet<BlockPos>();
        visited.add(center);
        pending.add(center);
        for (int removed = 0; !pending.isEmpty() && removed < limit && remainingEnergy(stack) >= COST
                && player.getMainHandItem() == stack; ) {
            var from = pending.removeFirst();
            for (var direction : Direction.values()) {
                var next = from.relative(direction);
                if (next.getY() < center.getY() || next.distManhattan(center) > limit || !visited.add(next)
                        || !world.isLoaded(next) || !world.getBlockState(next).is(origin.getBlock())) {
                    continue;
                }
                if (mineNeighbor(world, player, stack, next, origin.getDestroySpeed(world, center))) {
                    pending.addLast(next);
                    removed++;
                    if (removed >= limit || remainingEnergy(stack) < COST) {
                        break;
                    }
                }
            }
        }
    }

    private boolean mineNeighbor(ServerLevel world, ServerPlayer player, ItemStack stack, BlockPos pos, float hardness) {
        if (!world.isLoaded(pos) || !world.mayInteract(player, pos) || world.getBlockEntity(pos) != null) {
            return false;
        }
        var state = world.getBlockState(pos);
        float resistance = state.getDestroySpeed(world, pos);
        return resistance >= 0 && resistance <= hardness * 2 + 0.2F && isCorrectToolForDrops(stack, state)
                && player.gameMode.destroyBlock(pos) && !world.getBlockState(pos).equals(state);
    }
}
