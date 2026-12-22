package dev.mekenthalpy.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The default model supplies the face textures, UV orientation, tint and render layers for one cover. */
final class DuctCoverSkin {
    final ChunkRenderTypeSet layers;
    final TextureAtlasSprite particle;
    private final EnumMap<Direction, List<Surface>> faces = new EnumMap<>(Direction.class);

    DuctCoverSkin(BlockState state) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
        particle = model.getParticleIcon(ModelData.EMPTY);
        var types = model.getRenderTypes(state, RandomSource.create(42), ModelData.EMPTY);
        layers = types.isEmpty() ? ChunkRenderTypeSet.of(RenderType.solid()) : types;
        for (var face : Direction.values()) faces.put(face, new ArrayList<>());
        for (var layer : layers) {
            for (var face : Direction.values()) {
                for (var quad : model.getQuads(state, face, RandomSource.create(42), ModelData.EMPTY, layer)) {
                    add(layer, quad);
                }
            }
            for (var quad : model.getQuads(state, null, RandomSource.create(42), ModelData.EMPTY, layer)) add(layer, quad);
        }
        // A custom cube may supply only inset or split geometry. Keep the panel
        // intact on an unrepresented face, using the model's representative sprite.
        var fallback = new Surface(layers.iterator().next(), particle, -1, null);
        for (var surfaces : faces.values()) if (surfaces.isEmpty()) surfaces.add(fallback);
    }

    private void add(RenderType layer, BakedQuad quad) {
        var face = quad.getDirection();
        int[] vertices = quad.getVertices();
        float[] corners = new float[8];
        int mask = 0;
        for (int i = 0; i < vertices.length; i += IQuadTransformer.STRIDE) {
            float x = Float.intBitsToFloat(vertices[i + IQuadTransformer.POSITION]);
            float y = Float.intBitsToFloat(vertices[i + IQuadTransformer.POSITION + 1]);
            float z = Float.intBitsToFloat(vertices[i + IQuadTransformer.POSITION + 2]);
            float depth = (float) face.getAxis().choose(x, y, z);
            float outer = face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
            if (Math.abs(depth - outer) > .001F) return;
            float u = switch (face) {
                case NORTH -> 1 - x;
                case WEST -> z;
                case EAST -> 1 - z;
                default -> x;
            };
            float v = switch (face) {
                case UP -> z;
                case DOWN -> 1 - z;
                default -> 1 - y;
            };
            if (!onEdge(u) || !onEdge(v)) return;
            int corner = (u > .5F ? 1 : 0) | (v > .5F ? 2 : 0);
            mask |= 1 << corner;
            corners[corner] = Float.intBitsToFloat(vertices[i + IQuadTransformer.UV0]);
            corners[4 + corner] = Float.intBitsToFloat(vertices[i + IQuadTransformer.UV0 + 1]);
        }
        if (mask == 15) faces.get(face).add(new Surface(layer, quad.getSprite(), quad.getTintIndex(), corners));
    }

    private static boolean onEdge(float coordinate) {
        return Math.abs(coordinate) < .001F || Math.abs(coordinate - 1) < .001F;
    }

    void paint(BakedQuad template, Direction installedSide, @Nullable RenderType pass, Consumer<BakedQuad> output) {
        for (var surface : faces.get(template.getDirection())) {
            if (pass != null && pass != surface.layer) continue;
            int[] vertices = template.getVertices().clone();
            for (int i = IQuadTransformer.UV0; i < vertices.length; i += IQuadTransformer.STRIDE) {
                float u = template.getSprite().getUOffset(Float.intBitsToFloat(vertices[i]));
                float v = template.getSprite().getVOffset(Float.intBitsToFloat(vertices[i + 1]));
                vertices[i] = Float.floatToRawIntBits(surface.corners == null ? surface.sprite.getU(u) : surface.uv(0, u, v));
                vertices[i + 1] = Float.floatToRawIntBits(surface.corners == null ? surface.sprite.getV(v) : surface.uv(4, u, v));
            }
            // Duct block colors need to know which of six independent materials to consult.
            int tint = surface.tint < 0 ? -1 : surface.tint << 3 | installedSide.ordinal();
            output.accept(new BakedQuad(vertices, tint, template.getDirection(), surface.sprite, template.isShade(), template.hasAmbientOcclusion()));
        }
    }

    private record Surface(RenderType layer, TextureAtlasSprite sprite, int tint, float[] corners) {
        float uv(int offset, float u, float v) {
            return Mth.lerp(v, Mth.lerp(u, corners[offset], corners[offset + 1]), Mth.lerp(u, corners[offset + 2], corners[offset + 3]));
        }
    }
}
