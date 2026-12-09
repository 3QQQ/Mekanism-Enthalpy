package dev.mekenthalpy.explosive;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public final class PayloadGrenade extends ThrowableItemProjectile {
    private final Payload payload;

    PayloadGrenade(EntityType<? extends PayloadGrenade> type, Level level, Payload payload) {
        super(type, level);
        this.payload = payload;
        setItem(new ItemStack(EnthalpyExplosives.grenade(payload)));
    }

    @Override
    protected Item getDefaultItem() {
        return payload == null ? Items.AIR : EnthalpyExplosives.grenade(payload);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!isRemoved() && level() instanceof ServerLevel server) {
            discard();
            PayloadEffects.detonate(server, this, payload, hit.getLocation(), true);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (tickCount > 240) {
            discard();
        }
    }
}
