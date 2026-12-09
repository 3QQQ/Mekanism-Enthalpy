package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.fluid.PotionFluid;
import java.util.ArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class PotionInfuserItem extends PotionEquipmentItem {
    public static final int COST = 250;
    public static final int AUTOMATIC_VOLUME = 50;
    public static final int AUTOMATIC_COST = 50;

    PotionInfuserItem() {
        super("manual", "automatic");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }
        var stack = player.getItemInHand(hand);
        if (canInfuse(stack)) {
            if (!level.isClientSide) {
                infuse(stack, player, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (player.isShiftKeyDown() || !canInfuse(stack) || !target.isAlive()
                || target instanceof Player recipient && !canInfusePlayer(stack, player, recipient)) {
            return InteractionResult.PASS;
        }
        if (!player.level().isClientSide) {
            infuse(stack, player, target);
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    private static boolean canInfusePlayer(ItemStack stack, Player source, Player recipient) {
        if (recipient.isSpectator()) {
            return false;
        }
        boolean harmful = false;
        for (var effect : contents(stack).getAllEffects()) {
            harmful |= !effect.getEffect().value().isBeneficial();
        }
        return !harmful || source.canHarmPlayer(recipient)
                && (!(source.level() instanceof ServerLevel level) || level.getServer().isPvpAllowed());
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || player.isSpectator() || mode(stack) != 1
                || level.getGameTime() % 20 != 0 || player.getCooldowns().isOnCooldown(this)
                || volume(stack) < AUTOMATIC_VOLUME * PER_MB || remainingEnergy(stack) < AUTOMATIC_COST) {
            return;
        }
        var applicable = new ArrayList<MobEffectInstance>();
        for (var effect : appliedContents(stack, false).getAllEffects()) {
            var type = effect.getEffect().value();
            if (!type.isBeneficial() || type.isInstantenous() || effect.isInfiniteDuration()) {
                return;
            }
            var active = player.getEffect(effect.getEffect());
            if (active == null || !active.isInfiniteDuration() && active.getDuration() < 40
                    && active.getAmplifier() <= effect.getAmplifier()) {
                applicable.add(new MobEffectInstance(effect.getEffect(), Math.max(1, effect.getDuration() / 4),
                        effect.getAmplifier(), effect.isAmbient(), effect.isVisible(), effect.showIcon()));
            }
        }
        boolean applied = false;
        for (var effect : applicable) {
            applied |= player.addEffect(effect, player);
        }
        if (applied) {
            spend(stack, AUTOMATIC_COST);
            setVolume(stack, volume(stack) - AUTOMATIC_VOLUME * PER_MB);
            player.getCooldowns().addCooldown(this, 20);
        }
    }

    private boolean canInfuse(ItemStack stack) {
        return volume(stack) >= PotionFluid.BOTTLE * PER_MB && contents(stack).hasEffects() && remainingEnergy(stack) >= COST;
    }

    private void infuse(ItemStack stack, Player player, LivingEntity target) {
        if (player.getCooldowns().isOnCooldown(this) || !spend(stack, COST)) {
            return;
        }
        var dose = appliedContents(stack, false);
        setVolume(stack, volume(stack) - PotionFluid.BOTTLE * PER_MB);
        apply(dose, player, target);
        player.getCooldowns().addCooldown(this, 20);
    }
}
