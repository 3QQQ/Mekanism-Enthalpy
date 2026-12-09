package dev.mekenthalpy.explosive;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public final class GrenadeItem extends Item {
    private final Payload payload;

    GrenadeItem(Properties properties, Payload payload) {
        super(properties);
        this.payload = payload;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            var projectile = EnthalpyExplosives.projectile(payload).create(level);
            if (projectile == null) {
                return InteractionResultHolder.fail(stack);
            }
            projectile.setOwner(player);
            projectile.setPos(player.getX(), player.getEyeY() - .13, player.getZ());
            projectile.setItem(stack);
            projectile.shootFromRotation(player, player.getXRot(), player.getYRot(), -8, 1.2F, .8F);
            if (!level.addFreshEntity(projectile)) {
                return InteractionResultHolder.fail(stack);
            }
            stack.consume(1, player);
            player.getCooldowns().addCooldown(this, 8);
            level.playSound(null, player.blockPosition(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, .5F, .82F);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }
}
