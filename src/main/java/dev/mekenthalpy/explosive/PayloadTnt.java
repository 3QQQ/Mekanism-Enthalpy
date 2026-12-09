package dev.mekenthalpy.explosive;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class PayloadTnt extends PrimedTnt {
    private final Payload payload;
    @Nullable
    private UUID owner;

    PayloadTnt(EntityType<? extends PrimedTnt> type, Level level, Payload payload) {
        super(type, level);
        this.payload = payload;
        setBlockState(EnthalpyExplosives.block(payload).defaultBlockState());
    }

    void rememberOwner(@Nullable LivingEntity instigator) {
        owner = instigator == null ? null : instigator.getUUID();
    }

    @Override
    public LivingEntity getOwner() {
        return owner != null && level() instanceof ServerLevel server && server.getEntity(owner) instanceof LivingEntity living
                ? living : null;
    }

    @Override
    protected void explode() {
        if (level() instanceof ServerLevel server) {
            PayloadEffects.detonate(server, this, payload, position(), false);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner = tag.hasUUID("payload_owner") ? tag.getUUID("payload_owner") : null;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) {
            tag.putUUID("payload_owner", owner);
        }
    }
}
