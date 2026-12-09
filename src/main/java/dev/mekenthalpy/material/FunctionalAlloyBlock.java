package dev.mekenthalpy.material;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class FunctionalAlloyBlock extends Block {
    private static final MapCodec<FunctionalAlloyBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), ReinforcedGlassBlock.Finish.CODEC.fieldOf("finish").forGetter(block -> block.finish)
    ).apply(instance, FunctionalAlloyBlock::new));

    private final ReinforcedGlassBlock.Finish finish;

    FunctionalAlloyBlock(Properties properties, ReinforcedGlassBlock.Finish finish) {
        super(properties);
        this.finish = finish;
    }

    @Override
    protected MapCodec<FunctionalAlloyBlock> codec() {
        return CODEC;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return finish == ReinforcedGlassBlock.Finish.SIGNALUM;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return isSignalSource(state) ? 15 : 0;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        ReinforcedGlassBlock.applyContact(finish, level, entity);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        ReinforcedGlassBlock.applyContact(finish, level, entity);
    }
}
