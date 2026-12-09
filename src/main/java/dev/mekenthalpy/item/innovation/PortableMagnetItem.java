package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.filter.IngressFilter;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import java.util.Comparator;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class PortableMagnetItem extends FieldEquipmentItem {
    public static final int COST = 25;
    private static final int PULSE_COST = 200;
    private static final int PULSE_REACH = 64;
    private static final int MAX_TARGETS = 8;

    PortableMagnetItem() {
        super(50_000, 0, "off", "near", "far");
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return type == AugmentType.AREA || type == AugmentType.ITEM_FILTER || super.supportsAugment(type);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!player.isShiftKeyDown()) {
            return pulse(level, player, stack) ? InteractionResultHolder.sidedSuccess(stack, level.isClientSide)
                    : InteractionResultHolder.pass(stack);
        }
        var other = player.getItemInHand(otherHand(hand));
        if (other.is(net.minecraft.world.item.Items.PAPER)) {
            if (!level.isClientSide) {
                stack.remove(InnovationItems.FILTER);
                stack.remove(InnovationItems.FILTER_MODE);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        var upgrade = super.use(level, player, hand);
        if (upgrade.getResult() != InteractionResult.PASS) {
            return upgrade;
        }
        if (other.isEmpty() || other.getItem() instanceof FieldEquipmentItem) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            var current = stack.get(InnovationItems.FILTER);
            int rule = current != null && current.matches(other) && stack.getOrDefault(InnovationItems.FILTER_MODE, 1) == 1 ? 2 : 1;
            stack.set(InnovationItems.FILTER, MagnetFilter.from(other));
            stack.set(InnovationItems.FILTER_MODE, rule);
            player.displayClientMessage(Component.translatable(rule == 1 ? "message.mekenthalpy.magnet.allow"
                    : "message.mekenthalpy.magnet.deny", other.getHoverName()), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private boolean pulse(Level level, Player player, ItemStack stack) {
        int affordable = Math.min(MAX_TARGETS, (remainingEnergy(stack) - PULSE_COST) / COST);
        if (player.isSpectator() || affordable < 1 || !(player.pick(PULSE_REACH, 1, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, hit.getBlockPos())) {
            return false;
        }
        if (level.isClientSide) {
            return true;
        }
        var center = hit.getLocation();
        double radius = radius(stack);
        var filter = itemFilter(stack);
        var nearby = level.getEntitiesOfClass(ItemEntity.class, new AABB(center, center).inflate(radius), candidate -> candidate.isAlive()
                && !candidate.hasPickUpDelay() && candidate.distanceToSqr(center) <= radius * radius
                && candidate.distanceToSqr(player) > 0.5 && filter.test(candidate.getItem()) && player.hasLineOfSight(candidate));
        nearby.sort(Comparator.comparingDouble(entity -> entity.distanceToSqr(center)));
        int count = Math.min(nearby.size(), affordable);
        if (count == 0 || !spend(stack, PULSE_COST + count * COST)) {
            return false;
        }
        for (int i = 0; i < count; i++) {
            var target = nearby.get(i);
            target.setPos(player.position());
            target.setDeltaMovement(Vec3.ZERO);
            target.hurtMarked = true;
        }
        return true;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || player.isSpectator() || mode(stack) == 0
                || level.getGameTime() % 5 != 0 || remainingEnergy(stack) < COST) {
            return;
        }
        double radius = radius(stack);
        var filter = itemFilter(stack);
        var nearby = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(radius),
                candidate -> !candidate.hasPickUpDelay() && candidate.distanceToSqr(player) <= radius * radius
                        && candidate.distanceToSqr(player) > 0.5
                        && filter.test(candidate.getItem())
                        && player.hasLineOfSight(candidate));
        nearby.sort(Comparator.comparingDouble(player::distanceToSqr));
        for (int i = 0; i < Math.min(nearby.size(), MAX_TARGETS) && spend(stack, COST); i++) {
            var target = nearby.get(i);
            var direction = player.position().add(0, 0.65, 0).subtract(target.position());
            target.setDeltaMovement(direction.normalize().scale(Math.min(0.75, direction.length() * 0.30)));
            target.hurtMarked = true;
        }
    }

    private double radius(ItemStack stack) {
        return (mode(stack) == 2 ? 7 : 4) + rating(stack) - 1 + areaBonus(stack);
    }

    private Predicate<ItemStack> itemFilter(ItemStack stack) {
        var filter = EquipmentAugment.filter(isHardened(stack),
                activePart(stack, part -> part.part().getItem() instanceof IngressFilterItem),
                IngressFilter.Kind.ITEM);
        if (filter != null) {
            return filter::admits;
        }
        var sample = stack.get(InnovationItems.FILTER);
        boolean whitelist = stack.getOrDefault(InnovationItems.FILTER_MODE, 1) == 1;
        return candidate -> sample == null || sample.matches(candidate) == whitelist;
    }
}
