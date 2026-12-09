package dev.mekenthalpy.explosive;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class PayloadCart extends MinecartTNT {
    private final Payload payload;

    PayloadCart(EntityType<? extends MinecartTNT> type, Level level, Payload payload) {
        super(type, level);
        this.payload = payload;
    }

    @Override
    public BlockState getDefaultDisplayBlockState() {
        return EnthalpyExplosives.block(payload).defaultBlockState();
    }

    @Override
    protected Item getDropItem() {
        return EnthalpyExplosives.cartItem(payload);
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }

    @Override
    protected void explode(@Nullable DamageSource source, double speed) {
        if (!isRemoved() && level() instanceof ServerLevel server) {
            discard();
            PayloadEffects.detonate(server, this, payload, position(), false);
        }
    }
}
