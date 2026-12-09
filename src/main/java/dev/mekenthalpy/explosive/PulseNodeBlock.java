package dev.mekenthalpy.explosive;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class PulseNodeBlock extends Block {
    private static final MapCodec<PulseNodeBlock> CODEC = RecordCodecBuilder.mapCodec(builder -> builder.group(
            propertiesCodec(), Codec.BOOL.fieldOf("signal").forGetter(block -> block.signal)
    ).apply(builder, PulseNodeBlock::new));
    private final boolean signal;

    PulseNodeBlock(Properties properties, boolean signal) {
        super(properties);
        this.signal = signal;
    }

    @Override
    protected MapCodec<PulseNodeBlock> codec() {
        return CODEC;
    }

    void placePulse(ServerLevel level, BlockPos pos) {
        if (level.isEmptyBlock(pos) && level.setBlockAndUpdate(pos, defaultBlockState())) {
            level.scheduleTick(pos.immutable(), this, 200);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockState(pos).is(this)) {
            level.removeBlock(pos, false);
        }
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return signal;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return signal ? 15 : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return getSignal(state, level, pos, side);
    }
}
