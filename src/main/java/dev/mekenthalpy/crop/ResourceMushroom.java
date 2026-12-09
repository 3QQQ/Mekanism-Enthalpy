package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

final class ResourceMushroom extends BushBlock {
    static final IntegerProperty AGE = BlockStateProperties.AGE_4;
    private static final TagKey<Block> SUBSTRATES = TagKey.create(Registries.BLOCK, CultivationBlocks.id("resource_mushroom_substrates"));
    private static final MapCodec<ResourceMushroom> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), ResourceLocation.CODEC.fieldOf("spores").forGetter(block -> block.spores)
    ).apply(instance, ResourceMushroom::new));
    private final ResourceLocation spores;

    ResourceMushroom(Properties properties, ResourceLocation spores) {
        super(properties);
        this.spores = spores;
        registerDefaultState(defaultBlockState().setValue(AGE, 0));
    }

    @Override
    protected MapCodec<? extends BushBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(SUBSTRATES);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return state.getValue(AGE) < 4;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(AGE) < 4 && canSurvive(state, level, pos) && random.nextInt(8) == 0) {
            level.setBlock(pos, state.cycle(AGE), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(BuiltInRegistries.ITEM.get(spores));
    }
}
