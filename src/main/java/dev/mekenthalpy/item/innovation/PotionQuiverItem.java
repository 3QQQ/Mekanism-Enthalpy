package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.integration.curios.CuriosEquipment;
import dev.mekenthalpy.item.Holding;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class PotionQuiverItem extends PotionEquipmentItem {
    public static final int TIPPING_COST = 125;
    public static final int TIPPING_VOLUME = 50;
    private static final int BASE_ARROWS = 80;

    PotionQuiverItem() {
        super("ammunition", "tipped", "off");
    }

    private static int arrowCapacity(ItemStack stack) {
        return Holding.capacity(stack, BASE_ARROWS * integralProfile(stack).capacityMultiplier());
    }

    private static int arrows(ItemStack stack) {
        return stack.getOrDefault(InnovationItems.ARROWS, 0);
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return super.canRemoveHardening(stack) && arrows(stack) <= Holding.capacity(stack, BASE_ARROWS);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var other = otherHand(hand);
        var otherStack = player.getItemInHand(other);
        if (!player.isShiftKeyDown() && otherStack.is(Items.ARROW) && arrows(stack) < arrowCapacity(stack)) {
            if (!level.isClientSide) {
                int loaded = Math.min(arrowCapacity(stack) - arrows(stack), otherStack.getCount());
                otherStack.consume(loaded, player);
                stack.set(InnovationItems.ARROWS, arrows(stack) + loaded);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!player.isShiftKeyDown() && otherStack.isEmpty() && arrows(stack) < arrowCapacity(stack)
                && player.getInventory().items.stream().anyMatch(PotionQuiverItem::plainArrow)) {
            if (!level.isClientSide) {
                int amount = arrows(stack);
                for (var arrows : player.getInventory().items) {
                    if (!plainArrow(arrows)) {
                        continue;
                    }
                    int loaded = Math.min(arrowCapacity(stack) - amount, arrows.getCount());
                    arrows.consume(loaded, player);
                    amount += loaded;
                    if (amount == arrowCapacity(stack)) {
                        break;
                    }
                }
                stack.set(InnovationItems.ARROWS, amount);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (!player.isShiftKeyDown() && otherStack.isEmpty() && arrows(stack) > 0) {
            if (!level.isClientSide) {
                int unloaded = Math.min(64, arrows(stack));
                player.setItemInHand(other, new ItemStack(Items.ARROW, unloaded));
                stack.set(InnovationItems.ARROWS, arrows(stack) - unloaded);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    private static boolean plainArrow(ItemStack stack) {
        return stack.is(Items.ARROW) && stack.getComponentsPatch().isEmpty();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("tooltip.mekenthalpy.field.arrows", arrows(stack), arrowCapacity(stack))
                .withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent
    public static void findAmmo(LivingGetProjectileEvent event) {
        var weapon = event.getProjectileWeaponItemStack();
        if (!(event.getEntity() instanceof Player player) || player.hasInfiniteMaterials() || player.isSpectator()
                || !(weapon.getItem() instanceof ProjectileWeaponItem)
                || !event.getProjectileItemStack().isEmpty() && !event.getProjectileItemStack().is(Items.ARROW)) {
            return;
        }
        var source = select(player, weapon);
        if (source != null) {
            var candidate = source.ammo();
            candidate.set(InnovationItems.QUIVER_AMMO, true);
            event.setProjectileItemStack(candidate);
        }
    }

    private static Source select(Player player, ItemStack weapon) {
        if (!(weapon.getItem() instanceof ProjectileWeaponItem launcher)) {
            return null;
        }
        var candidates = launcher.getAllSupportedProjectiles(weapon);
        var inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            var source = fromQuiver(inv.getItem(slot), candidates);
            if (source != null) {
                return source;
            }
        }
        var equipped = CuriosEquipment.equipped(player);
        for (int slot = 0; equipped != null && slot < equipped.getSlots(); slot++) {
            var source = fromQuiver(equipped.getStackInSlot(slot), candidates);
            if (source != null) {
                return source;
            }
        }
        return null;
    }

    private static Source fromQuiver(ItemStack quiver, Predicate<ItemStack> candidates) {
        if (!(quiver.getItem() instanceof PotionQuiverItem item) || item.mode(quiver) == 2 || arrows(quiver) == 0) {
            return null;
        }
        boolean tipped = item.mode(quiver) == 1 && volume(quiver) >= TIPPING_VOLUME * PER_MB && contents(quiver).hasEffects()
                && item.remainingEnergy(quiver) >= TIPPING_COST;
        var ammo = new ItemStack(tipped ? Items.TIPPED_ARROW : Items.ARROW);
        if (tipped) {
            var raw = contents(quiver);
            var applied = appliedContents(quiver, true);
            if (applied != raw && raw.potion().isPresent()) {
                ammo.set(DataComponents.POTION_CONTENTS, raw);
                ammo.set(DataComponents.ITEM_NAME, ammo.getHoverName());
            }
            ammo.set(DataComponents.POTION_CONTENTS, applied);
        }
        return candidates.test(ammo) ? new Source(quiver, ammo, tipped) : null;
    }

    public static boolean isSample(ItemStack ammo) {
        return ammo.getOrDefault(InnovationItems.QUIVER_AMMO, false);
    }

    public static ItemStack settle(ItemStack weapon, ItemStack sample, LivingEntity entity) {
        if (!(entity instanceof Player player) || player.hasInfiniteMaterials() || player.isSpectator()) {
            return ItemStack.EMPTY;
        }
        var ammo = sample.copyWithCount(1);
        ammo.remove(InnovationItems.QUIVER_AMMO);
        if (player.level().isClientSide) {
            return ammo;
        }
        var source = select(player, weapon);
        if (source == null || !ItemStack.isSameItemSameComponents(ammo, source.ammo())) {
            return ItemStack.EMPTY;
        }
        var quiver = source.quiver();
        if (source.tipped()) {
            if (!((PotionQuiverItem) quiver.getItem()).spend(quiver, TIPPING_COST)) {
                return ItemStack.EMPTY;
            }
            setVolume(quiver, volume(quiver) - TIPPING_VOLUME * PER_MB);
        }
        quiver.set(InnovationItems.ARROWS, arrows(quiver) - 1);
        return ammo;
    }

    private record Source(ItemStack quiver, ItemStack ammo, boolean tipped) {
    }
}
