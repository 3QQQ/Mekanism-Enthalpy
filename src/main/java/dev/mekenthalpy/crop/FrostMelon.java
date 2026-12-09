package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class FrostMelon extends Block {
    private static final MapCodec<FrostMelon> CODEC = simpleCodec(FrostMelon::new);

    FrostMelon(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<FrostMelon> codec() {
        return CODEC;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var top = pos.above();
        if (level.isEmptyBlock(top) && Blocks.SNOW.defaultBlockState().canSurvive(level, top)) {
            level.setBlockAndUpdate(top, Blocks.SNOW.defaultBlockState());
        }
    }
}
