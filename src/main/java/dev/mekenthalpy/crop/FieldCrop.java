package dev.mekenthalpy.crop;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class FieldCrop extends CropBlock {
    private static final MapCodec<FieldCrop> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(),
            ResourceLocation.CODEC.fieldOf("seed").forGetter(crop -> crop.seed),
            ResourceLocation.CODEC.fieldOf("produce").forGetter(crop -> crop.produce),
            Codec.intRange(0, 6).fieldOf("regrowth_age").forGetter(crop -> crop.regrowthAge),
            Codec.BOOL.fieldOf("thorny").forGetter(crop -> crop.thorny)
    ).apply(instance, FieldCrop::new));

    private final ResourceLocation seed;
    private final ResourceLocation produce;
    private final int regrowthAge;
    private final boolean thorny;

    FieldCrop(Properties properties, ResourceLocation seed, ResourceLocation produce, int regrowthAge, boolean thorny) {
        super(properties);
        this.seed = seed;
        this.produce = produce;
        this.regrowthAge = regrowthAge;
        this.thorny = thorny;
    }

    @Override
    public MapCodec<? extends CropBlock> codec() {
        return CODEC;
    }

    @Override
    protected ItemLike getBaseSeedId() {
        return BuiltInRegistries.ITEM.get(seed);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (regrowthAge == 0 || !isMaxAge(state)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.setBlock(pos, getStateForAge(regrowthAge), Block.UPDATE_CLIENTS)) {
            popResource(level, pos, new ItemStack(BuiltInRegistries.ITEM.get(produce)));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (thorny && getAge(state) >= 5 && entity instanceof LivingEntity) {
            entity.makeStuckInBlock(state, new Vec3(0.72, 0.85, 0.72));
            if (!level.isClientSide && level.getGameTime() % 20 == 0) {
                entity.hurt(level.damageSources().sweetBerryBush(), 1);
            }
        }
        super.entityInside(state, level, pos, entity);
    }
}
