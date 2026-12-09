package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.EnthalpyItems;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EnthalpyCrops {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    public static final DeferredBlock<CropBlock> BARLEY = BLOCKS.register("barley_crop",
            () -> new BarleyCrop(properties()));
    public static final DeferredBlock<CornCrop> CORN = BLOCKS.register("corn_crop", () -> new CornCrop(properties()));
    public static final DeferredBlock<CropBlock> RICE = BLOCKS.register("rice_crop", () -> new RiceCrop(properties()));
    public static final DeferredBlock<AmaranthCrop> AMARANTH = BLOCKS.register("amaranth_crop", () -> new AmaranthCrop(properties()));

    private EnthalpyCrops() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY);
    }

    private static final class BarleyCrop extends CropBlock {
        private static final MapCodec<BarleyCrop> CODEC = simpleCodec(BarleyCrop::new);

        private BarleyCrop(Properties properties) {
            super(properties);
        }

        @Override
        public MapCodec<? extends CropBlock> codec() {
            return CODEC;
        }

        @Override
        protected ItemLike getBaseSeedId() {
            return EnthalpyItems.BARLEY_SEEDS.get();
        }
    }

    private static final class RiceCrop extends CropBlock {
        private static final MapCodec<RiceCrop> CODEC = simpleCodec(RiceCrop::new);

        private RiceCrop(Properties properties) {
            super(properties);
        }

        @Override
        public MapCodec<? extends CropBlock> codec() {
            return CODEC;
        }

        @Override
        protected ItemLike getBaseSeedId() {
            return EnthalpyItems.RICE_SEEDS.get();
        }
    }
}
