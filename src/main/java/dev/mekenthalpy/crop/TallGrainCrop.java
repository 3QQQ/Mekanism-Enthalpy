package dev.mekenthalpy.crop;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public abstract class TallGrainCrop extends CropBlock {
    public static final int TALL_AGE = 4;
    private static final VoxelShape STALK_SHAPE = Block.box(2, 0, 2, 14, 16, 14);
    private static final VoxelShape TOP_SHAPE = Block.box(2, 0, 2, 14, 12, 14);

    protected TallGrainCrop(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(getAgeProperty(), BlockStateProperties.DOUBLE_BLOCK_HALF);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (isUpper(state)) {
            return TOP_SHAPE;
        }
        return getAge(state) >= tallAge() ? STALK_SHAPE : super.getShape(state, level, pos, context);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (!isUpper(state)) {
            return super.canSurvive(state, level, pos);
        }
        var base = level.getBlockState(pos.below());
        return base.is(this) && !isUpper(base) && getAge(base) >= tallAge();
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !isUpper(state) && super.isRandomlyTicking(state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!isUpper(state) && getAge(state) < ageLimit(level, pos)) {
            super.randomTick(state, level, pos, random);
            updateTop(level, pos);
        }
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        var base = isUpper(state) ? pos.below() : pos;
        var crop = level.getBlockState(base);
        return crop.is(this) && !isUpper(crop) && getAge(crop) < ageLimit(level, base);
    }

    @Override
    public void growCrops(Level level, BlockPos pos, BlockState state) {
        var base = isUpper(state) ? pos.below() : pos;
        var crop = level.getBlockState(base);
        if (!crop.is(this) || isUpper(crop)) {
            return;
        }
        int current = getAge(crop);
        int next = Math.min(ageLimit(level, base), current + getBonemealAgeIncrease(level));
        if (next > current) {
            level.setBlock(base, getStateForAge(next), Block.UPDATE_CLIENTS);
            updateTop(level, base);
        }
    }

    protected int tallAge() {
        return TALL_AGE;
    }

    private int ageLimit(LevelReader level, BlockPos base) {
        var abovePos = base.above();
        if (level.isOutsideBuildHeight(abovePos)) {
            return tallAge() - 1;
        }
        var above = level.getBlockState(abovePos);
        return above.isAir() || above.is(this) && isUpper(above) ? getMaxAge() : tallAge() - 1;
    }

    private void updateTop(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(this) && getAge(state) >= tallAge() && ageLimit(level, pos) >= tallAge()) {
            var top = state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
            if (!level.getBlockState(pos.above()).equals(top)) {
                level.setBlock(pos.above(), top, Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!level.isClientSide && !replacement.is(this) && (isUpper(state) || getAge(state) >= tallAge())) {
            var otherPos = isUpper(state) ? pos.below() : pos.above();
            var other = level.getBlockState(otherPos);
            if (other.is(this) && isUpper(state) != isUpper(other)) {
                // The half that was broken supplies the loot. Removing its partner only clears the shape.
                level.setBlock(otherPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
            }
        }
        super.onRemove(state, level, pos, replacement, moving);
    }

    private static boolean isUpper(BlockState state) {
        return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
    }
}
