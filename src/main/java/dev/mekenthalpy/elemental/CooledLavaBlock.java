package dev.mekenthalpy.elemental;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class CooledLavaBlock extends Block {
    static final int THAW_TICKS = 120;

    CooledLavaBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState previous, boolean movedByPiston) {
        super.onPlace(state, level, pos, previous, movedByPiston);
        if (!level.isClientSide && !previous.is(this)) {
            level.scheduleTick(pos, this, THAW_TICKS);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
    }
}
