package dev.mekenthalpy.elemental;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

public final class ElementalBolt extends ThrowableItemProjectile {
    private final ElementKind kind;

    ElementalBolt(EntityType<? extends ElementalBolt> type, Level world, ElementKind kind) {
        super(type, world);
        this.kind = kind;
        setItem(new ItemStack(EnthalpyElementals.powder(kind)));
    }

    public ElementKind kind() {
        return kind;
    }

    @Override
    protected Item getDefaultItem() {
        return kind == null ? Items.AIR : EnthalpyElementals.powder(kind);
    }

    @Override
    protected double getDefaultGravity() {
        return kind == ElementKind.BASALZ ? 0 : .032;
    }

    @Override
    protected boolean canHitEntity(net.minecraft.world.entity.Entity entity) {
        return !(entity instanceof ElementalMob mob && mob.kind() == kind) && super.canHitEntity(entity);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!(level() instanceof ServerLevel world)) {
            return;
        }
        var type = world.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(EnthalpyElementals.projectileDamage(kind));
        var target = hit.getEntity();
        if (target.hurt(new DamageSource(type, this, getOwner()), kind.boltDamage) && target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(EnthalpyElementals.effect(kind), kind == ElementKind.BASALZ ? 140 : 110));
        }
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!level().isClientSide) {
            discard();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > 160 && !level().isClientSide) {
            discard();
        }
    }
}
