package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

public final class FertileSoil extends Block {
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 3);
    private static final MapCodec<FertileSoil> CODEC = simpleCodec(FertileSoil::new);

    FertileSoil(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CHARGE, 3));
    }

    @Override
    protected MapCodec<FertileSoil> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override
    public BlockState getToolModifiedState(BlockState state, UseOnContext context, ItemAbility ability, boolean simulate) {
        if (ability == ItemAbilities.HOE_TILL && context.getItemInHand().canPerformAction(ability)
                && context.getClickedFace() != Direction.DOWN && context.getLevel().isEmptyBlock(context.getClickedPos().above())) {
            return CultivationBlocks.TILLED_SOIL.get().defaultBlockState().setValue(CHARGE, state.getValue(CHARGE));
        }
        return super.getToolModifiedState(state, context, ability, simulate);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return replenish(stack, state, level, pos, player);
    }

    private static ItemInteractionResult replenish(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        int charge = state.getValue(CHARGE);
        if (!stack.is(Items.BONE_MEAL) || charge == 3) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide && level.setBlock(pos, state.setValue(CHARGE, charge + 1), Block.UPDATE_CLIENTS)) {
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    public static boolean isGrowingCrop(BlockState state) {
        return state.getBlock() instanceof CropBlock crop && !crop.isMaxAge(state)
                || state.getBlock() instanceof StemBlock && state.getValue(StemBlock.AGE) < 7;
    }

    static final class Tilled extends FarmBlock {
        private static final MapCodec<FarmBlock> CODEC = simpleCodec(Tilled::new);

        Tilled(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(CHARGE, 3).setValue(MOISTURE, 7));
        }

        @Override
        public MapCodec<FarmBlock> codec() {
            return CODEC;
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(CHARGE);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int charge = state.getValue(CHARGE);
            if (charge == 0) {
                super.randomTick(state, level, pos, random);
                return;
            }
            var above = pos.above();
            var plant = level.getBlockState(above);
            if (isGrowingCrop(plant)) {
                plant.randomTick(level, above, random);
                if (!level.getBlockState(above).equals(plant)) {
                    state = state.setValue(CHARGE, charge - 1);
                }
            }
            level.setBlock(pos, state.setValue(MOISTURE, 7), Block.UPDATE_CLIENTS);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!state.canSurvive(level, pos)) {
                level.setBlockAndUpdate(pos, CultivationBlocks.FERTILE_SOIL.get().defaultBlockState()
                        .setValue(CHARGE, state.getValue(CHARGE)));
            }
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            return replenish(stack, state, level, pos, player);
        }
    }
}
