package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.RenderTypeGroup;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.joml.Vector3f;

@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class ConnectedGlassModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Integer> NEIGHBORS = new ModelProperty<>();
    private final Map<Direction, Face> faces;

    private ConnectedGlassModel(BakedModel standalone, Map<Direction, Face> faces) {
        super(standalone);
        this.faces = faces;
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterGeometryLoaders event) {
        IGeometryLoader<Geometry> loader = (json, parser) -> Geometry.INSTANCE;
        event.register(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "connected_glass"), loader);
    }

    private static int bit(int x, int y, int z) {
        return 1 << ((y + 1) * 9 + (z + 1) * 3 + x + 1);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        // A diagonal neighbour and the block in front of it both fit in the chunk renderer's one-block halo.
        int neighbors = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = -1; y <= 1; y++) {
            for (int z = -1; z <= 1; z++) {
                for (int x = -1; x <= 1; x++) {
                    if (level.getBlockState(cursor.setWithOffset(pos, x, y, z)).is(state.getBlock())) {
                        neighbors |= bit(x, y, z);
                    }
                }
            }
        }
        return data.derive().with(NEIGHBORS, neighbors).build();
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
          ModelData data, @Nullable RenderType renderType) {
        Integer neighbors = data.get(NEIGHBORS);
        if (side == null || neighbors == null) {
            return super.getQuads(state, side, random, data, renderType);
        }
        return faces.get(side).quads(neighbors);
    }

    private enum Geometry implements IUnbakedGeometry<Geometry> {
        INSTANCE;

        @Override
        public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
              Function<Material, TextureAtlasSprite> sprites, ModelState transform, ItemOverrides overrides) {
            TextureAtlasSprite framed = sprites.apply(context.getMaterial("framed"));
            TextureAtlasSprite horizontal = sprites.apply(context.getMaterial("horizontal_edge"));
            TextureAtlasSprite vertical = sprites.apply(context.getMaterial("vertical_edge"));
            TextureAtlasSprite inside = sprites.apply(context.getMaterial("inside_corner"));
            TextureAtlasSprite clear = sprites.apply(context.getMaterial("clear"));
            var standalone = new SimpleBakedModel.Builder(context.useAmbientOcclusion(), context.useBlockLight(),
                    context.isGui3d(), context.getTransforms(), overrides).particle(framed);
            var bakery = new FaceBakery();
            var faces = new EnumMap<Direction, Face>(Direction.class);
            for (Direction face : Direction.values()) {
                boolean sideFace = face.getAxis().isHorizontal();
                Direction right = sideFace ? face.getCounterClockWise() : Direction.EAST;
                Direction down = sideFace ? Direction.DOWN : (face == Direction.UP ? Direction.SOUTH : Direction.NORTH);
                Direction normal = transform.getRotation().rotateTransform(face);
                Face variants = new Face(normal, transform.getRotation().rotateTransform(right), transform.getRotation().rotateTransform(down));
                var from = new Vector3f(0);
                var to = new Vector3f(16);
                var entire = new BlockFaceUV(new float[]{0, 0, 16, 16}, 0);
                BakedQuad single = bakeQuad(bakery, face, transform, from, to, entire, framed);
                standalone.addCulledFace(normal, single);
                List<BakedQuad> singleFace = List.of(single);
                List<BakedQuad> clearFace = List.of(bakeQuad(bakery, face, transform, from, to, entire, clear));
                Quarter[] quarters = new Quarter[4];
                for (int i = 0; i < 4; i++) {
                    boolean highU = (i & 1) != 0;
                    boolean highV = (i & 2) != 0;
                    Vector3f min = new Vector3f(0);
                    Vector3f max = new Vector3f(16);
                    keepHalf(min, max, highU ? right : right.getOpposite());
                    keepHalf(min, max, highV ? down : down.getOpposite());
                    float u = highU ? 8 : 0;
                    float v = highV ? 8 : 0;
                    var uv = new BlockFaceUV(new float[]{u, v, u + 8, v + 8}, 0);
                    quarters[i] = new Quarter(bakeQuad(bakery, face, transform, min, max, uv, framed),
                            bakeQuad(bakery, face, transform, min, max, uv, horizontal),
                            bakeQuad(bakery, face, transform, min, max, uv, vertical),
                            bakeQuad(bakery, face, transform, min, max, uv, inside),
                            bakeQuad(bakery, face, transform, min, max, uv, clear));
                }
                for (int mask = 0; mask < 256; mask++) {
                    if ((mask & 15) == 0) {
                        variants.byMask.add(singleFace);
                    } else if (mask == 255) {
                        variants.byMask.add(clearFace);
                    } else {
                        variants.byMask.add(List.of(quarters[0].select(mask, 0), quarters[1].select(mask, 1),
                                quarters[2].select(mask, 2), quarters[3].select(mask, 3)));
                    }
                }
                faces.put(normal, variants);
            }
            ResourceLocation type = context.getRenderTypeHint();
            return new ConnectedGlassModel(standalone.build(type == null ? RenderTypeGroup.EMPTY : context.getRenderType(type)), faces);
        }

        private static void keepHalf(Vector3f min, Vector3f max, Direction direction) {
            Vector3f bound = direction.getAxisDirection() == Direction.AxisDirection.POSITIVE ? min : max;
            bound.setComponent(direction.getAxis().ordinal(), 8);
        }

        private static BakedQuad bakeQuad(FaceBakery bakery, Direction face, ModelState transform, Vector3f min,
              Vector3f max, BlockFaceUV uv, TextureAtlasSprite sprite) {
            return bakery.bakeQuad(min, max, new BlockElementFace(face, -1, "", uv), sprite, face, transform, null, true);
        }
    }

    private record Quarter(BakedQuad corner, BakedQuad horizontal, BakedQuad vertical, BakedQuad inside, BakedQuad clear) {
        BakedQuad select(int mask, int quarter) {
            boolean joinedX = (mask & (1 << (quarter & 1))) != 0;
            boolean joinedY = (mask & (4 << (quarter >> 1))) != 0;
            if (!joinedX) {
                return joinedY ? vertical : corner;
            }
            if (!joinedY) {
                return horizontal;
            }
            return (mask & (16 << quarter)) == 0 ? inside : clear;
        }
    }

    private static final class Face {
        // Four cardinal offsets, then the four diagonals in UV reading order.
        private static final int[] DU = {-1, 1, 0, 0, -1, 1, -1, 1};
        private static final int[] DV = {0, 0, -1, 1, -1, -1, 1, 1};
        private final int[] neighbor = new int[8];
        private final int[] cover = new int[8];
        private final List<List<BakedQuad>> byMask = new ArrayList<>(256);

        Face(Direction normal, Direction right, Direction down) {
            for (int i = 0; i < 8; i++) {
                int x = DU[i] * right.getStepX() + DV[i] * down.getStepX();
                int y = DU[i] * right.getStepY() + DV[i] * down.getStepY();
                int z = DU[i] * right.getStepZ() + DV[i] * down.getStepZ();
                neighbor[i] = bit(x, y, z);
                cover[i] = bit(x + normal.getStepX(), y + normal.getStepY(), z + normal.getStepZ());
            }
        }

        List<BakedQuad> quads(int nearby) {
            int mask = 0;
            for (int i = 0; i < 8; i++) {
                if ((nearby & neighbor[i]) != 0 && (nearby & cover[i]) == 0) {
                    mask |= 1 << i;
                }
            }
            return byMask.get(mask);
        }
    }
}
