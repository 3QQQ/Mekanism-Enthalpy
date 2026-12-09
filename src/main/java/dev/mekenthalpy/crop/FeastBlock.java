package dev.mekenthalpy.crop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

class FeastBlock extends Block {
    static final int SERVINGS = 7;
    private static final MapCodec<FeastBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(),
            Codec.intRange(1, 20).fieldOf("nutrition").forGetter(block -> block.nutrition),
            Codec.FLOAT.fieldOf("saturation").forGetter(block -> block.saturation),
            ResourceLocation.CODEC.optionalFieldOf("serving", CultivationBlocks.id("none")).forGetter(block -> block.serving),
            MobEffectInstance.CODEC.optionalFieldOf("effect").forGetter(block -> block.effect)
    ).apply(instance, FeastBlock::new));
    private static final VoxelShape[] SHAPES = new VoxelShape[SERVINGS];

    static {
        for (int bite = 0; bite < SERVINGS; bite++) {
            SHAPES[bite] = box(1 + bite * 2, 0, 1, 15, 8, 15);
        }
    }

    private final int nutrition;
    private final float saturation;
    private final ResourceLocation serving;
    private final Optional<MobEffectInstance> effect;

    FeastBlock(Properties properties, int nutrition, float saturation, ResourceLocation serving) {
        this(properties, nutrition, saturation, serving, Optional.empty());
    }

    FeastBlock(Properties properties, int nutrition, float saturation, ResourceLocation serving, Optional<MobEffectInstance> effect) {
        super(properties);
        this.nutrition = nutrition;
        this.saturation = saturation;
        this.serving = serving;
        this.effect = effect;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.BITES, 0));
    }

    @Override
    protected MapCodec<? extends FeastBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.BITES);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(BlockStateProperties.BITES)];
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return 2 * (SERVINGS - state.getValue(BlockStateProperties.BITES));
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var servingItem = BuiltInRegistries.ITEM.getOptional(serving);
        if (servingItem.isEmpty() && !player.canEat(effect.isPresent())) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            servingItem.ifPresentOrElse(item -> popResource(level, pos, new ItemStack(item)), () -> {
                player.awardStat(Stats.EAT_CAKE_SLICE);
                player.getFoodData().eat(nutrition, saturation);
                onServing(level, pos, player);
            });
            int nextBite = state.getValue(BlockStateProperties.BITES) + 1;
            if (nextBite < SERVINGS) {
                level.setBlockAndUpdate(pos, state.setValue(BlockStateProperties.BITES, nextBite));
            } else {
                level.removeBlock(pos, false);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    protected void onServing(Level level, BlockPos pos, Player player) {
        effect.ifPresent(instance -> player.addEffect(new MobEffectInstance(instance)));
    }
}
