package dev.mekenthalpy.client;

import dev.mekenthalpy.duct.DuctCover;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import javax.annotation.Nullable;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.NamedRenderTypeManager;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Use the same block face sprites in a bound cover's item template and on its installed plate. */
final class DuctCoverItemModel extends BakedModelWrapper<BakedModel> {
    private final LoadingCache<BlockState, DuctCoverSkin> skins;
    private final LoadingCache<BlockState, BakedModel> plates = CacheBuilder.newBuilder().maximumSize(512)
          .build(CacheLoader.from(this::bakePlate));
    private final ItemOverrides overrides = new ItemOverrides() {
        @Override
        public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level, @Nullable LivingEntity holder, int seed) {
            var base = originalModel.getOverrides().resolve(originalModel, stack, level, holder, seed);
            if (base != null && base != originalModel) return base;
            var state = DuctCover.material(stack);
            if (state.isAir()) return originalModel;
            return plates.getUnchecked(state);
        }
    };

    DuctCoverItemModel(BakedModel original, LoadingCache<BlockState, DuctCoverSkin> skins) {
        super(original);
        this.skins = skins;
    }

    @Override
    public ItemOverrides getOverrides() { return overrides; }

    private BakedModel bakePlate(BlockState state) {
        var skin = skins.getUnchecked(state);
        var builder = new SimpleBakedModel.Builder(originalModel.useAmbientOcclusion(), originalModel.usesBlockLight(),
              originalModel.isGui3d(), originalModel.getTransforms(), ItemOverrides.EMPTY).particle(skin.particle);
        var random = RandomSource.create(0);
        for (var side : Direction.values()) {
            for (var quad : originalModel.getQuads(null, side, random, ModelData.EMPTY, null)) {
                skin.paint(quad, side, null, result -> builder.addCulledFace(side, result));
            }
        }
        for (var quad : originalModel.getQuads(null, null, random, ModelData.EMPTY, null)) {
            skin.paint(quad, quad.getDirection(), null, builder::addUnculledFace);
        }
        // The thin item uses the same template, including its display transforms, for glass and stone.
        String layer = skin.layers.contains(RenderType.translucent()) ? "translucent"
              : skin.layers.contains(RenderType.cutoutMipped()) || skin.layers.contains(RenderType.cutout()) ? "cutout" : "solid";
        return builder.build(NamedRenderTypeManager.get(ResourceLocation.withDefaultNamespace(layer)));
    }
}
