package dev.mekenthalpy.explosive;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.elemental.EnthalpyElementals;
import mekanism.api.radiation.IRadiationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class PayloadEffects {
    private static final TagKey<Block> EXCAVATABLE = tag("excavatable");
    private static final TagKey<Block> SIGNAL_TARGETS = tag("redstone_pulse_targets");
    private static final int FIELD_TICKS = 200;
    private static final ExplosionDamageCalculator EXCAVATION = new ExplosionDamageCalculator() {
        @Override
        public boolean shouldBlockExplode(Explosion explosion, BlockGetter level, BlockPos pos, BlockState state, float power) {
            return state.is(EXCAVATABLE) && !state.hasBlockEntity();
        }

        @Override
        public boolean shouldDamageEntity(Explosion explosion, Entity target) {
            return false;
        }

        @Override
        public float getKnockbackMultiplier(Entity target) {
            return 0;
        }
    };

    private PayloadEffects() {
    }

    static void detonate(ServerLevel world, Entity source, Payload payload, Vec3 location, boolean grenade) {
        int radius = grenade ? 5 : 9;
        var center = BlockPos.containing(location);
        var owner = switch (source) {
            case PayloadTnt tnt -> tnt.getOwner();
            case Projectile projectile when projectile.getOwner() instanceof LivingEntity living -> living;
            default -> null;
        };

        switch (payload) {
            case STANDARD -> world.explode(source, location.x, location.y, location.z, 4F, Level.ExplosionInteraction.TNT);
            case NUKE -> {
                world.explode(source, location.x, location.y, location.z, grenade ? 6F : 9F, Level.ExplosionInteraction.TNT);
                if (IRadiationManager.INSTANCE.isRadiationEnabled()) {
                    IRadiationManager.INSTANCE.radiate(world, center, 0.03);
                }
            }
            case EARTH -> {
                world.explode(source, Explosion.getDefaultDamageSource(world, source), EXCAVATION,
                        location.x, location.y, location.z, radius, false, Level.ExplosionInteraction.TNT);
                for (var living : entities(world, location, radius)) {
                    living.addEffect(new MobEffectInstance(EnthalpyElementals.SUNDERED, 140, 1));
                }
            }
            default -> {
                world.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 2F, .95F);
                world.sendParticles(ParticleTypes.EXPLOSION_EMITTER, location.x, location.y, location.z, 1, 0, 0, 0, 0);
                applyField(world, owner, payload, center, location, radius);
            }
        }
    }

    private static void applyField(ServerLevel world, LivingEntity owner, Payload payload, BlockPos center, Vec3 origin, int radius) {
        switch (payload) {
            case ENDER -> {
                if (world.getFluidState(center).is(FluidTags.WATER)) {
                    return;
                }
                var cloud = cloud(world, origin, radius, ParticleTypes.PORTAL);
                if (owner != null) {
                    cloud.setOwner(owner);
                }
                cloud.addEffect(new MobEffectInstance(EnthalpyExplosives.DISRUPTED, 80));
                world.addFreshEntity(cloud);
                for (var target : entities(world, origin, radius)) {
                    if (target.getType() == EntityType.ENDERMAN || target.getType() == EntityType.ENDERMITE) {
                        target.addEffect(new MobEffectInstance(EnthalpyExplosives.DISRUPTED, 300));
                        target.hurt(world.damageSources().magic(), 4F);
                    }
                }
            }
            case SLIME -> {
                for (var target : entities(world, origin, radius)) {
                    var delta = target.position().subtract(origin);
                    target.push(delta.x * .18, .72, delta.z * .18);
                    target.hurtMarked = true;
                    target.addEffect(new MobEffectInstance(EnthalpyExplosives.BOUNCING, FIELD_TICKS));
                }
            }
            case LIGHTNING -> strike(world, owner, center, origin, radius);
            case REDSTONE -> {
                affectBlocks(world, owner, center, radius, payload);
                world.addFreshEntity(cloud(world, origin, radius, ParticleTypes.ELECTRIC_SPARK));
            }
            case GLOWSTONE -> {
                affectBlocks(world, owner, center, radius, payload);
                world.addFreshEntity(cloud(world, origin, radius, ParticleTypes.WAX_ON));
                for (var target : entities(world, origin, radius)) {
                    if (target.getType().is(EntityTypeTags.UNDEAD)) {
                        target.hurt(world.damageSources().magic(), 4F);
                        target.igniteForSeconds(3);
                    }
                }
            }
            case FIRE, ICE, PHYTO -> {
                affectBlocks(world, owner, center, radius, payload);
                for (var target : entities(world, origin, radius)) {
                    if (payload == Payload.FIRE) {
                        target.igniteForSeconds(6);
                    } else if (payload == Payload.ICE) {
                        target.addEffect(new MobEffectInstance(EnthalpyElementals.CHILLED, 160, 1));
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void affectBlocks(ServerLevel world, LivingEntity owner, BlockPos center, int radius, Payload payload) {
        int nodes = 0;
        for (var position : BlockPos.withinManhattan(center, radius, radius, radius)) {
            if (position.distSqr(center) > (long) radius * radius || !mayEdit(world, owner, position)) {
                continue;
            }
            var state = world.getBlockState(position);
            switch (payload) {
                case GLOWSTONE -> {
                    if ((position.getX() - center.getX()) % 4 == 0 && (position.getZ() - center.getZ()) % 4 == 0
                            && (position.getY() - center.getY()) % 4 == 0 && state.isAir()) {
                        EnthalpyExplosives.RADIANCE.get().placePulse(world, position);
                    }
                }
                case REDSTONE -> {
                    if (nodes < 128 && state.is(SIGNAL_TARGETS)) {
                        for (var side : Direction.values()) {
                            var adjacent = position.relative(side);
                            if (adjacent.distSqr(center) <= (long) radius * radius && mayEdit(world, owner, adjacent)
                                    && world.isEmptyBlock(adjacent)) {
                                EnthalpyExplosives.SIGNAL.get().placePulse(world, adjacent);
                                nodes++;
                                break;
                            }
                        }
                    }
                }
                case FIRE -> {
                    if (state.isAir() && position.distManhattan(center) % 3 == 0
                            && BaseFireBlock.canBePlacedAt(world, position, Direction.UP)) {
                        world.setBlockAndUpdate(position, BaseFireBlock.getState(world, position));
                    }
                }
                case ICE -> {
                    if (state.is(Blocks.WATER) && state.getFluidState().isSource()) {
                        world.setBlockAndUpdate(position, Blocks.FROSTED_ICE.defaultBlockState());
                        world.scheduleTick(position, Blocks.FROSTED_ICE, 90);
                    }
                }
                case PHYTO -> {
                    if ((state.is(BlockTags.CROPS) || state.is(Blocks.GRASS_BLOCK))
                            && state.getBlock() instanceof BonemealableBlock crop
                            && crop.isValidBonemealTarget(world, position, state)
                            && crop.isBonemealSuccess(world, world.random, position, state)) {
                        crop.performBonemeal(world, world.random, position, state);
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void strike(ServerLevel world, LivingEntity owner, BlockPos center, Vec3 origin, int radius) {
        int strikes = 0;
        for (var target : entities(world, origin, radius)) {
            target.addEffect(new MobEffectInstance(EnthalpyElementals.SHOCKED, 160, 1));
            if (strikes < 3 && spawnBolt(world, owner, target.blockPosition())) {
                strikes++;
            }
        }
        if (strikes == 0) {
            spawnBolt(world, owner, center);
        }
    }

    private static boolean spawnBolt(ServerLevel world, LivingEntity owner, BlockPos pos) {
        if (!mayEdit(world, owner, pos)) {
            return false;
        }
        var bolt = EntityType.LIGHTNING_BOLT.create(world);
        if (bolt == null) {
            return false;
        }
        bolt.setPos(Vec3.atBottomCenterOf(pos));
        return world.addFreshEntity(bolt);
    }

    private static boolean mayEdit(ServerLevel world, LivingEntity owner, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.isLoaded(pos) && world.getWorldBorder().isWithinBounds(pos)
                && (!(owner instanceof Player player) || world.mayInteract(player, pos));
    }

    private static java.util.List<LivingEntity> entities(ServerLevel world, Vec3 center, int radius) {
        return world.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> entity.isAlive() && !entity.isSpectator() && entity.distanceToSqr(center) <= (long) radius * radius);
    }

    private static AreaEffectCloud cloud(ServerLevel world, Vec3 center, int radius, ParticleOptions particles) {
        var cloud = new AreaEffectCloud(world, center.x, center.y, center.z);
        cloud.setWaitTime(0);
        cloud.setRadius(radius);
        cloud.setDuration(FIELD_TICKS);
        cloud.setRadiusOnUse(0);
        cloud.setRadiusPerTick(0);
        cloud.setParticle(particles);
        return cloud;
    }

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path));
    }
}
