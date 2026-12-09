package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.item.CultivationItems;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

final class FlaxCrop extends TallGrainCrop {
    private static final MapCodec<FlaxCrop> CODEC = simpleCodec(FlaxCrop::new);
    private static final IntegerProperty AGE = IntegerProperty.create("age", 0, 6);

    FlaxCrop(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<? extends CropBlock> codec() {
        return CODEC;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return CultivationItems.seeds(CultivationBlocks.Crop.FLAX).get();
    }

    @Override
    protected IntegerProperty getAgeProperty() {
        return AGE;
    }

    @Override
    public int getMaxAge() {
        return 6;
    }

    @Override
    protected int tallAge() {
        return 2;
    }
}
