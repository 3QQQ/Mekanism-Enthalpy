package dev.mekenthalpy.explosive;

import dev.mekenthalpy.Enthalpy;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
final class PayloadStatus extends MobEffect {
    private static final Map<LivingEntity, Double> BOUNCES = new WeakHashMap<>();
    private final boolean rift;

    PayloadStatus(MobEffectCategory category, int color, boolean rift) {
        super(category, color);
        this.rift = rift;
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return rift && duration % 10 == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity entity, int amplifier) {
        if (!(entity.level() instanceof ServerLevel level) || entity.isInWater() || enderMob(entity)) {
            return true;
        }
        var random = entity.getRandom();
        for (int attempt = 0; attempt < 9; attempt++) {
            int dx = random.nextIntBetweenInclusive(-24, 24);
            int dz = random.nextIntBetweenInclusive(-24, 24);
            if (dx * dx + dz * dz < 25) {
                continue;
            }
            double x = entity.getX() + dx;
            double y = entity.getY() + random.nextIntBetweenInclusive(-5, 7);
            double z = entity.getZ() + dz;
            if (level.isLoaded(BlockPos.containing(x, y, z)) && entity.randomTeleport(x, y, z, true)) {
                break;
            }
        }
        return true;
    }

    private static boolean enderMob(LivingEntity entity) {
        return entity.getType() == EntityType.ENDERMAN || entity.getType() == EntityType.ENDERMITE;
    }

    @SubscribeEvent
    public static void keepEnderMobsGrounded(EntityTeleportEvent event) {
        if (event.getEntity() instanceof LivingEntity living && enderMob(living)
                && living.hasEffect(EnthalpyExplosives.DISRUPTED)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void recordBounce(LivingFallEvent event) {
        var entity = event.getEntity();
        if (entity.level() instanceof ServerLevel && entity.hasEffect(EnthalpyExplosives.BOUNCING)
                && event.getDistance() > 1 && !entity.isShiftKeyDown()) {
            BOUNCES.put(entity, Math.min(1.1, .25 + .08 * event.getDistance()));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void finishBounce(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof LivingEntity living && living.level() instanceof ServerLevel) {
            var strength = BOUNCES.remove(living);
            if (strength != null) {
                var velocity = living.getDeltaMovement();
                living.setDeltaMovement(velocity.x, strength, velocity.z);
                living.hurtMarked = true;
            }
        }
    }
}
