package dev.mekenthalpy.elemental;

import java.util.Comparator;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

final class ElementalCombatGoal extends Goal {
    private final ElementalMob elemental;
    private int shotDelay;
    private int pathDelay;

    ElementalCombatGoal(ElementalMob elemental) {
        this.elemental = elemental;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        return elemental.getTarget() != null && elemental.canStrike(elemental.getTarget());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void stop() {
        elemental.getNavigation().stop();
        pathDelay = 0;
    }

    @Override
    public void tick() {
        var target = elemental.getTarget();
        if (target == null || !(elemental.level() instanceof ServerLevel world)) {
            return;
        }

        shotDelay = Math.max(0, shotDelay - 1);
        pathDelay = Math.max(0, pathDelay - 1);
        elemental.getLookControl().setLookAt(target, 30F, 30F);
        double distance = elemental.distanceToSqr(target);
        switch (elemental.kind()) {
            case BASALZ -> fightWithOrbit(world, target, distance);
            case BLITZ -> keepDistance(world, target, distance);
            case BLIZZ -> hoverAndHail(world, target, distance);
        }
    }

    private void fightWithOrbit(ServerLevel world, LivingEntity target, double distance) {
        if (elemental.orbitCount() == 0) {
            retreat(target, 7);
            return;
        }
        if (distance > 10 && pathDelay == 0) {
            elemental.getNavigation().moveTo(target, 1.15);
            pathDelay = 8;
        } else if (distance <= 10) {
            elemental.getNavigation().stop();
        }
        if (shotDelay > 0) {
            return;
        }

        var candidates = world.getEntitiesOfClass(LivingEntity.class, elemental.getBoundingBox().inflate(4),
                other -> elemental.canStrike(other) && elemental.distanceToSqr(other) <= 16
                        && elemental.getSensing().hasLineOfSight(other));
        var contact = candidates.stream().min(Comparator.comparingDouble(elemental::distanceToSqr)).orElse(null);
        if (contact == null) {
            return;
        }
        float phase = elemental.tickCount * .13F + (elemental.orbitCount() - 1) * Mth.TWO_PI / ElementalMob.ORBIT_CAPACITY;
        var origin = elemental.position().add(Mth.cos(phase) * .95, .95, Mth.sin(phase) * .95);
        if (send(world, origin, center(contact).subtract(origin), .9F)) {
            elemental.consumeOrb();
            shotDelay = 7;
        }
    }

    private void keepDistance(ServerLevel world, LivingEntity target, double distance) {
        if (distance < 20 * 20) {
            retreat(target, 12);
        } else if (pathDelay == 0) {
            if (distance > 24 * 24) {
                elemental.getNavigation().moveTo(target, .95);
            } else {
                elemental.getNavigation().stop();
            }
            pathDelay = 8;
        }

        if (shotDelay == 0 && distance <= 24 * 24 && elemental.getSensing().hasLineOfSight(target)) {
            var origin = elemental.position().add(0, 1.12, 0);
            var aim = center(target).subtract(origin);
            var arc = aim.add(0, aim.horizontalDistanceSqr() * .013, 0);
            if (send(world, origin, arc, 1.12F)) {
                shotDelay = 20;
            }
        }
    }

    private void hoverAndHail(ServerLevel world, LivingEntity target, double distance) {
        var center = target.position();
        var angle = (elemental.tickCount + (elemental.getId() & 31)) * .105F;
        var position = center.add(Mth.cos(angle) * 4, 4.8, Mth.sin(angle) * 4);
        if (world.isLoaded(BlockPos.containing(position)) && world.getBlockState(BlockPos.containing(position)).isAir()) {
            elemental.getMoveControl().setWantedPosition(position.x, position.y, position.z, .85);
        }
        if (shotDelay == 0 && distance < 20 * 20 && elemental.getY() > target.getY() + 2
                && elemental.getSensing().hasLineOfSight(target)) {
            var random = elemental.getRandom();
            boolean fired = false;
            for (int i = 0; i < 3; i++) {
                double dx = i == 0 ? 0 : random.nextDouble() * 4 - 2;
                double dz = i == 0 ? 0 : random.nextDouble() * 4 - 2;
                var above = center.add(dx, 4.4 + i * .35, dz);
                fired |= send(world, above, new Vec3(0, -1, 0), .52F);
            }
            if (fired) {
                shotDelay = 28;
            }
        }
    }

    private void retreat(LivingEntity target, int range) {
        if (pathDelay > 0) {
            return;
        }
        var escape = DefaultRandomPos.getPosAway(elemental, range, 5, target.position());
        if (escape != null) {
            elemental.getNavigation().moveTo(escape.x, escape.y, escape.z, 1.15);
        }
        pathDelay = 9;
    }

    private boolean send(ServerLevel world, Vec3 origin, Vec3 direction, float speed) {
        var at = BlockPos.containing(origin);
        if (world.isOutsideBuildHeight(at) || !world.isLoaded(at) || !world.getBlockState(at).getCollisionShape(world, at).isEmpty()) {
            return false;
        }
        var bolt = EnthalpyElementals.bolt(elemental.kind()).create(world);
        if (bolt == null) {
            return false;
        }
        bolt.setOwner(elemental);
        bolt.setPos(origin);
        bolt.shoot(direction.x, direction.y, direction.z, speed, .18F);
        if (!world.addFreshEntity(bolt)) {
            return false;
        }
        elemental.playSound(elemental.kind() == ElementKind.BLITZ ? SoundEvents.BREEZE_SHOOT : SoundEvents.BLAZE_SHOOT,
                .55F, elemental.kind() == ElementKind.BLIZZ ? 1.35F : .9F);
        return true;
    }

    private static Vec3 center(LivingEntity entity) {
        return entity.position().add(0, entity.getBbHeight() * .6, 0);
    }
}
