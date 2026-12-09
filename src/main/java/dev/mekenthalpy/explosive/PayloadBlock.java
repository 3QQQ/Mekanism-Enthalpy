package dev.mekenthalpy.explosive;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jetbrains.annotations.Nullable;

public final class PayloadBlock extends TntBlock {
    private static final MapCodec<TntBlock> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            propertiesCodec(),
            Payload.CODEC.fieldOf("kind").forGetter(block -> ((PayloadBlock) block).payload)
    ).apply(builder, PayloadBlock::new));

    private final Payload payload;

    PayloadBlock(Properties properties, Payload payload) {
        super(properties);
        this.payload = payload;
    }

    @Override
    public MapCodec<TntBlock> codec() {
        return CODEC;
    }

    @Override
    public void onCaughtFire(BlockState state, Level level, BlockPos pos, @Nullable Direction face, @Nullable LivingEntity igniter) {
        if (level instanceof ServerLevel server) {
            prime(server, pos, igniter, 80);
        }
    }

    @Override
    public void wasExploded(Level level, BlockPos pos, Explosion explosion) {
        if (level instanceof ServerLevel server) {
            prime(server, pos, explosion.getIndirectSourceEntity(), 12 + level.random.nextInt(16));
        }
    }

    boolean prime(ServerLevel level, BlockPos pos, @Nullable LivingEntity igniter, int fuse) {
        var primed = EnthalpyExplosives.primed(payload).create(level);
        if (primed == null) {
            return false;
        }
        primed.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        primed.setFuse(fuse);
        primed.rememberOwner(igniter);
        primed.setDeltaMovement(0, .18, 0);
        if (!level.addFreshEntity(primed)) {
            return false;
        }
        level.playSound(null, pos, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1, 1);
        level.gameEvent(igniter, GameEvent.PRIME_FUSE, pos);
        return true;
    }

}
