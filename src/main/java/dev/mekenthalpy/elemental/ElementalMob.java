package dev.mekenthalpy.elemental;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public final class ElementalMob extends Monster {
    public static final int ORBIT_CAPACITY = 8;
    private static final int RECHARGE_TICKS = 100;
    private static final EntityDataAccessor<Integer> ORBIT =
            SynchedEntityData.defineId(ElementalMob.class, EntityDataSerializers.INT);

    private final ElementKind kind;
    private int recharge;

    ElementalMob(EntityType<? extends ElementalMob> type, Level world, ElementKind kind) {
        super(type, world);
        this.kind = kind;
        xpReward = 8;
        if (kind == ElementKind.BLIZZ) {
            moveControl = new FlyingMoveControl(this, 20, true);
            navigation = new FlyingPathNavigation(this, world);
            setNoGravity(true);
            goalSelector.addGoal(7, new WaterAvoidingRandomFlyingGoal(this, .65));
        } else {
            goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, .7));
        }
        if (kind == ElementKind.BASALZ) {
            entityData.set(ORBIT, ORBIT_CAPACITY);
        }
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new ElementalCombatGoal(this));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ORBIT, 0);
    }

    public ElementKind kind() {
        return kind;
    }

    public int orbitCount() {
        return entityData.get(ORBIT);
    }

    void consumeOrb() {
        int next = orbitCount() - 1;
        entityData.set(ORBIT, next);
        if (next == 0) {
            recharge = RECHARGE_TICKS;
        }
    }

    boolean canStrike(LivingEntity target) {
        return target.isAlive() && !target.isSpectator() && target != this && !isAlliedTo(target)
                && (!(target instanceof ElementalMob elemental) || elemental.kind != kind)
                && (!(target instanceof Player player) || !player.hasInfiniteMaterials());
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide && kind == ElementKind.BASALZ && recharge > 0 && --recharge == 0) {
            entityData.set(ORBIT, ORBIT_CAPACITY);
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return switch (kind) {
            case BASALZ -> SoundEvents.BLAZE_AMBIENT;
            case BLITZ -> SoundEvents.BREEZE_IDLE_GROUND;
            case BLIZZ -> SoundEvents.SNOW_GOLEM_AMBIENT;
        };
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return switch (kind) {
            case BASALZ -> SoundEvents.BLAZE_HURT;
            case BLITZ -> SoundEvents.BREEZE_HURT;
            case BLIZZ -> SoundEvents.SNOW_GOLEM_HURT;
        };
    }

    @Override
    protected SoundEvent getDeathSound() {
        return switch (kind) {
            case BASALZ -> SoundEvents.BLAZE_DEATH;
            case BLITZ -> SoundEvents.BREEZE_DEATH;
            case BLIZZ -> SoundEvents.SNOW_GOLEM_DEATH;
        };
    }

    @Override
    public boolean causeFallDamage(float distance, float damageMultiplier, DamageSource source) {
        return kind != ElementKind.BLIZZ && super.causeFallDamage(distance, damageMultiplier, source);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (kind == ElementKind.BASALZ) {
            tag.putInt("Orbit", orbitCount());
            tag.putInt("Recharge", recharge);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (kind == ElementKind.BASALZ) {
            int orbit = tag.contains("Orbit") ? Math.clamp(tag.getInt("Orbit"), 0, ORBIT_CAPACITY) : ORBIT_CAPACITY;
            entityData.set(ORBIT, orbit);
            recharge = orbit == 0 ? Math.clamp(tag.getInt("Recharge"), 1, RECHARGE_TICKS) : 0;
        }
    }
}
