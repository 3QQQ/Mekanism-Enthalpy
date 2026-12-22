package dev.mekenthalpy.machine;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.CreatureCapsules;
import dev.mekenthalpy.machine.AutomationBlocks.Variant;
import java.util.HashSet;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

final class FieldActions {
    private static final TagKey<Item> USABLE = TagKey.create(Registries.ITEM,
          ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "activator_tools"));
    private FakePlayer actor;

    static boolean canUse(ItemStack stack) {
        return stack.getItem() instanceof BlockItem || stack.is(USABLE);
    }

    boolean run(ServerLevel level, AutomationTile tile, BasicInventorySlot input, BasicInventorySlot output) {
        UUID owner = tile.getOwnerUUID();
        Direction front = tile.getDirection();
        BlockPos target = tile.getBlockPos().relative(front);
        if (owner == null || !level.isLoaded(target) || !level.getWorldBorder().isWithinBounds(target)) return false;
        if (actor == null || actor.level() != level || !owner.equals(actor.getUUID())) {
            actor = new FakePlayer(level, new GameProfile(owner, "[MKE Device]"));
            actor.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        }
        if (actor.isCreative() || actor.isSpectator() || !level.mayInteract(actor, target)) return false;
        var center = tile.getBlockPos().getCenter().relative(front, 0.51);
        actor.moveTo(center.x, center.y - actor.getEyeHeight(), center.z, front.toYRot(), 0);
        actor.getInventory().clearContent();
        ItemStack held = input.getStack().copy();
        actor.setItemInHand(InteractionHand.MAIN_HAND, held);
        try {
            if (tile.variant() == Variant.CAPTURE) {
                var area = new AABB(target.relative(front)).inflate(1);
                for (var mob : level.getEntitiesOfClass(Mob.class, area, CreatureCapsules::eligible)) {
                    if (!actor.hasLineOfSight(mob)) continue;
                    var caught = CreatureCapsules.capture(level, actor, mob, true);
                    if (!caught.isEmpty()) {
                        input.shrinkStack(1, Action.EXECUTE);
                        AutomationTile.insert(output, caught);
                        return true;
                    }
                }
                return false;
            }
            var state = level.getBlockState(target);
            if (state.hasBlockEntity()) return false;
            boolean worked;
            if (tile.variant() == Variant.BREAKER) {
                if (state.isAir() || state.getDestroySpeed(level, target) < 0 || !state.getFluidState().isEmpty()
                      || !actor.hasCorrectToolForDrops(state)) return false;
                var area = new AABB(target).inflate(0.15);
                var before = new HashSet<>(level.getEntitiesOfClass(ItemEntity.class, area));
                worked = actor.gameMode.destroyBlock(target);
                if (worked) {
                    // Only collect fresh world drops after NeoForge has applied its drop events.
                    for (var entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
                        if (before.contains(entity) || !entity.isAlive()) continue;
                        var left = output.insertItem(entity.getItem().copy(), Action.EXECUTE, AutomationType.INTERNAL);
                        if (left.isEmpty()) entity.discard();
                        else entity.setItem(left);
                    }
                }
            } else {
                if (!canUse(held) || (held.getItem() instanceof BlockItem && !state.canBeReplaced())) return false;
                Direction hitSide = held.getItem() instanceof BlockItem ? front.getOpposite() : Direction.UP;
                if (!actor.mayUseItemAt(target, hitSide, held)) return false;
                var hit = new BlockHitResult(target.getCenter().add(Vec3.atLowerCornerOf(hitSide.getNormal()).scale(0.5)),
                      hitSide, target, false);
                worked = actor.gameMode.useItemOn(actor, level, held, InteractionHand.MAIN_HAND, hit).consumesAction();
            }
            var remaining = actor.getMainHandItem().copy();
            if (remaining.isEmpty() || remaining.getItem() == input.getStack().getItem()) input.setStack(remaining);
            else {
                input.setStack(ItemStack.EMPTY);
                returnStack(level, target, output, remaining);
            }
            actor.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            for (int i = 0; i < actor.getInventory().getContainerSize(); i++) {
                returnStack(level, target, output, actor.getInventory().getItem(i));
            }
            return worked;
        } finally {
            actor.getInventory().clearContent();
        }
    }

    private static void returnStack(ServerLevel level, BlockPos pos, BasicInventorySlot output, ItemStack stack) {
        if (stack.isEmpty()) return;
        var left = output.insertItem(stack.copy(), Action.EXECUTE, AutomationType.INTERNAL);
        if (!left.isEmpty()) net.minecraft.world.level.block.Block.popResource(level, pos, left);
    }
}
