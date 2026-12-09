package dev.mekenthalpy.material;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

final class PackedGunpowderBlock extends FallingBlock {
    private static final MapCodec<PackedGunpowderBlock> CODEC = simpleCodec(PackedGunpowderBlock::new);
    private static final float BLAST_RADIUS = 4;

    PackedGunpowderBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<PackedGunpowderBlock> codec() {
        return CODEC;
    }

    @Override
    public int getDustColor(BlockState state, BlockGetter level, BlockPos pos) {
        return 0xFF484447;
    }

    @Override
    public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return true;
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 100;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        return 15;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.FLINT_AND_STEEL) && !stack.is(Items.FIRE_CHARGE)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (level instanceof ServerLevel server && ignite(server, pos, player) && !player.getAbilities().instabuild) {
            if (stack.is(Items.FLINT_AND_STEEL)) {
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            } else {
                stack.shrink(1);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void onCaughtFire(BlockState state, Level level, BlockPos pos, @Nullable Direction face, @Nullable LivingEntity igniter) {
        if (level instanceof ServerLevel server) {
            ignite(server, pos, igniter);
        }
    }

    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        var pos = hit.getBlockPos();
        if (level instanceof ServerLevel server && projectile.isOnFire() && projectile.mayInteract(server, pos)) {
            ignite(server, pos, projectile.getOwner() instanceof LivingEntity owner ? owner : null);
        }
    }

    @Override
    public boolean dropFromExplosion(Explosion explosion) {
        return false;
    }

    @Override
    public void wasExploded(Level level, BlockPos pos, Explosion explosion) {
        if (level instanceof ServerLevel server) {
            // Schedule chain blasts as saved entities instead of recursively exploding inside the current blast.
            var primed = new PrimedTnt(server, pos.getX() + .5, pos.getY(), pos.getZ() + .5, explosion.getIndirectSourceEntity());
            primed.setFuse(2);
            server.addFreshEntity(primed);
        }
    }

    private boolean ignite(ServerLevel level, BlockPos pos, @Nullable LivingEntity source) {
        if (!level.getBlockState(pos).is(this) || !level.removeBlock(pos, false)) {
            return false;
        }
        level.explode(source, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, BLAST_RADIUS, Level.ExplosionInteraction.BLOCK);
        return true;
    }
}
