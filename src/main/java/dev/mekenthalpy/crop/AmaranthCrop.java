package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.item.EnthalpyItems;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;

public final class AmaranthCrop extends TallGrainCrop {
    private static final MapCodec<AmaranthCrop> CODEC = simpleCodec(AmaranthCrop::new);

    public AmaranthCrop(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<? extends CropBlock> codec() {
        return CODEC;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return EnthalpyItems.AMARANTH_SEEDS.get();
    }
}
