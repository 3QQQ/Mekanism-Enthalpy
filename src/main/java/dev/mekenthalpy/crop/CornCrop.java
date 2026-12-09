package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.item.EnthalpyItems;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;

public final class CornCrop extends TallGrainCrop {
    private static final MapCodec<CornCrop> CODEC = simpleCodec(CornCrop::new);

    public CornCrop(Properties properties) {
        super(properties);
    }

    @Override
    public MapCodec<? extends CropBlock> codec() {
        return CODEC;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return EnthalpyItems.CORN_SEEDS.get();
    }
}
