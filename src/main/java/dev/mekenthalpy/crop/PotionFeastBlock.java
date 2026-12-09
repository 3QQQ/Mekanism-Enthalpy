package dev.mekenthalpy.crop;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

final class PotionFeastBlock extends FeastBlock implements EntityBlock {
    private static final MapCodec<PotionFeastBlock> CODEC = simpleCodec(PotionFeastBlock::new);

    PotionFeastBlock(Properties properties) {
        super(properties, 2, 0.35F, CultivationBlocks.id("none"));
    }

    @Override
    protected MapCodec<? extends FeastBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Filling(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Filling filling) {
            filling.contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            filling.setChanged();
        }
    }

    @Override
    protected void onServing(Level level, BlockPos pos, Player player) {
        if (level.getBlockEntity(pos) instanceof Filling filling) {
            filling.contents.forEachEffect(effect -> {
                var type = effect.getEffect().value();
                if (type.isInstantenous()) {
                    type.applyInstantenousEffect(null, null, player, effect.getAmplifier(), 1D / SERVINGS);
                } else {
                    int ticks = Math.max(1, effect.getDuration() / SERVINGS);
                    player.addEffect(new MobEffectInstance(effect.getEffect(), ticks, effect.getAmplifier(),
                            effect.isAmbient(), effect.isVisible(), effect.showIcon()));
                }
            });
        }
    }

    static final class Filling extends BlockEntity {
        private PotionContents contents = PotionContents.EMPTY;

        Filling(BlockPos pos, BlockState state) {
            super(CultivationBlocks.POTION_FILLING.get(), pos, state);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            PotionContents.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), contents)
                    .result().ifPresent(value -> tag.put("filling", value));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            contents = tag.contains("filling")
                    ? PotionContents.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get("filling"))
                            .result().orElse(PotionContents.EMPTY)
                    : PotionContents.EMPTY;
        }
    }
}
