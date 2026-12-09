package dev.mekenthalpy.crop;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class CultivationEffects {
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Enthalpy.MOD_ID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Enthalpy.MOD_ID);
    public static final DeferredHolder<MobEffect, MobEffect> PANACEA =
            EFFECTS.register("panacea", () -> new MealEffect(0x7DA7D2));
    public static final DeferredHolder<MobEffect, MobEffect> CLARITY =
            EFFECTS.register("clarity", () -> new MealEffect(0x87C952));
    private static final DeferredHolder<AttachmentType<?>, AttachmentType<Boolean>> BOTTLED =
            ATTACHMENTS.register("bottled_experience", () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    private static final ThreadLocal<Boolean> BOTTLE_AWARD = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> STORED_GRANT = new ThreadLocal<>();

    private CultivationEffects() {
    }

    public static void register(IEventBus bus) {
        EFFECTS.register(bus);
        ATTACHMENTS.register(bus);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void cleanse(EntityTickEvent.Pre event) {
        if (event.getEntity() instanceof LivingEntity entity && !entity.level().isClientSide && entity.hasEffect(PANACEA)) {
            entity.getActiveEffects().stream()
                    .filter(effect -> !effect.isAmbient() && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                    .map(MobEffectInstance::getEffect).toList().forEach(entity::removeEffect);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void enhanceFreshExperience(PlayerXpEvent.XpChange event) {
        if (event.getAmount() <= 0 || Boolean.TRUE.equals(STORED_GRANT.get())) {
            return;
        }
        var effect = event.getEntity().getEffect(CLARITY);
        if (effect != null) {
            long scaled = (long) event.getAmount() * (6L + effect.getAmplifier()) / 5;
            int remaining = Integer.MAX_VALUE - Math.max(0, event.getEntity().totalExperience);
            event.setAmount((int) Math.min(Math.max(event.getAmount(), scaled), remaining));
        }
    }

    public static void giveStoredExperience(Player player, int points) {
        fromStoredExperience(() -> player.giveExperiencePoints(points));
    }

    public static void fromStoredExperience(Runnable action) {
        inContext(STORED_GRANT, action);
    }

    public static void fromExperienceBottle(Runnable action) {
        inContext(BOTTLE_AWARD, action);
    }

    private static void inContext(ThreadLocal<Boolean> context, Runnable action) {
        if (Boolean.TRUE.equals(context.get())) {
            action.run();
        } else {
            context.set(true);
            try {
                action.run();
            } finally {
                context.remove();
            }
        }
    }

    public static boolean awardingBottledExperience() {
        return Boolean.TRUE.equals(BOTTLE_AWARD.get());
    }

    public static boolean bottledExperience(ExperienceOrb orb) {
        return Boolean.TRUE.equals(orb.getExistingDataOrNull(BOTTLED));
    }

    public static void markBottledExperience(ExperienceOrb orb) {
        orb.setData(BOTTLED, true);
    }

    private static final class MealEffect extends MobEffect {
        private MealEffect(int color) {
            super(MobEffectCategory.BENEFICIAL, color);
        }
    }
}
