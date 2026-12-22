package dev.mekenthalpy.client;

import dev.mekenthalpy.Enthalpy;
import com.google.common.cache.CacheBuilder;
import com.google.common.cache.CacheLoader;
import com.google.common.cache.LoadingCache;
import dev.mekenthalpy.duct.DuctBlock;
import dev.mekenthalpy.duct.DuctCover;
import dev.mekenthalpy.duct.Ducts;
import dev.mekenthalpy.duct.DuctCoverGeometry;
import dev.mekenthalpy.duct.DuctTile;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.BlockElementFace;
import net.minecraft.client.renderer.block.model.BlockFaceUV;
import net.minecraft.client.renderer.block.model.FaceBakery;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Vector3f;

/** Covers are part of the chunk mesh, with baked quads cached by material and face. */
@EventBusSubscriber(modid = Enthalpy.MOD_ID, value = Dist.CLIENT)
public final class DuctCoverModel extends BakedModelWrapper<BakedModel> {
    private static final Set<String> DUCTS = Set.of("item_duct", "fluid_duct", "energy_duct",
          "signalum_item_duct", "signalum_fluid_duct", "cryo_energy_duct");
    private record Key(BlockState material, Direction side, boolean opening, @Nullable RenderType layer) {}
    private record AttachmentKey(int code, Direction side) {}

    // A resource reload builds new meshes and sprites together. Chunk workers
    // finishing with an old model cannot insert stale atlas UVs into the new cache.
    private static final class BakedCovers {
        final LoadingCache<BlockState, DuctCoverSkin> skins = CacheBuilder.newBuilder().maximumSize(512)
              .build(CacheLoader.from(DuctCoverSkin::new));
        final LoadingCache<Key, List<BakedQuad>> quads = CacheBuilder.newBuilder().maximumSize(4096)
              .build(CacheLoader.from((Key key) -> create(key, skins.getUnchecked(key.material))));
        final Map<AttachmentKey, List<BakedQuad>> attachments = new ConcurrentHashMap<>();
    }

    private final BakedCovers cache;

    private DuctCoverModel(BakedModel original, BakedCovers cache) {
        super(original);
        this.cache = cache;
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var cache = new BakedCovers();
        event.getModels().computeIfPresent(net.minecraft.client.resources.model.ModelResourceLocation.inventory(
              net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "duct_cover")),
              (key, model) -> new DuctCoverItemModel(model, cache.skins));
        event.getModels().replaceAll((key, model) ->
              key.id().getNamespace().equals(Enthalpy.MOD_ID) && DUCTS.contains(key.id().getPath())
                    && !key.getVariant().equals("inventory") ? new DuctCoverModel(model, cache) : model);
    }

    @SubscribeEvent
    public static void coverBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> {
            int side = tint & 7;
            if (tint < 0 || level == null || pos == null || side >= 6 || !(level.getBlockEntity(pos) instanceof DuctTile tile)) return -1;
            var material = tile.coverMaterial(Direction.from3DDataValue(side));
            return material.isAir() ? -1 : Minecraft.getInstance().getBlockColors().getColor(material, level, pos, tint >>> 3);
        }, Ducts.ITEM.get(), Ducts.FLUID.get(), Ducts.ENERGY.get(), Ducts.SIGNALUM_ITEM.get(), Ducts.SIGNALUM_FLUID.get(), Ducts.CRYO.get());
    }

    @SubscribeEvent
    public static void coverItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> {
            if (tint < 0) return -1;
            var material = DuctCover.material(stack);
            return material.isAir() ? -1 : 0xff000000 | Minecraft.getInstance().getBlockColors().getColor(material, null, null, tint >>> 3);
        }, Ducts.COVER.get());
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        var types = super.getRenderTypes(state, random, data);
        var materials = data.get(DuctTile.COVER_MODELS);
        if (materials != null) for (var material : materials) {
            if (material.isAir()) continue;
            var extra = cache.skins.getUnchecked(material).layers;
            for (var layer : extra) if (!types.contains(layer)) {
                types = ChunkRenderTypeSet.union(types, extra);
                break;
            }
        }
        return types;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random,
          ModelData data, @Nullable RenderType layer) {
        var materials = data.get(DuctTile.COVER_MODELS);
        boolean renderBase = state == null || materials == null || layer == null || super.getRenderTypes(state, random, data).contains(layer);
        List<BakedQuad> base = renderBase ? super.getQuads(state, side, random, data, layer) : List.of();
        if (state == null || side != null) return base;
        Integer attachment = data.get(DuctTile.ATTACHMENT_MODEL);
        var attachmentFace = DuctBlock.attachmentFace(state);
        boolean hasAttachment = (layer == null || layer == RenderType.solid()) && attachment != null && attachment != 0 && attachmentFace != null;
        if (!hasAttachment && materials == null) return base;
        var result = new ArrayList<>(base);
        if (hasAttachment) result.addAll(cache.attachments.computeIfAbsent(new AttachmentKey(attachment, attachmentFace),
              DuctCoverModel::attachmentQuads));
        if (materials != null) for (var face : Direction.values()) {
            var material = materials.get(face.ordinal());
            if (material.isAir() || layer != null && !cache.skins.getUnchecked(material).layers.contains(layer)) continue;
            result.addAll(cache.quads.getUnchecked(new Key(material, face, DuctBlock.coverOpening(state, face), layer)));
        }
        return result;
    }

    // Attachments all have the same low-profile metal mount. The colored collar
    // is split into two narrow bands when both a function and a filter are fitted.
    private static List<BakedQuad> attachmentQuads(AttachmentKey key) {
        int module = key.code() & 7;
        var result = new ArrayList<BakedQuad>();
        if (module != 0) {
            String mark = switch (module) {
                case 1 -> "servo";
                case 2 -> "turbo";
                case 3 -> "retriever";
                case 4 -> "regulator";
                case 5 -> "distributor";
                case 6 -> "cap";
                default -> "filter";
            };
            band(result, oriented(key.side(), 3.8, 3.8, 1.15, 12.2, 12.2, 1.85), mark);
        }
        if ((key.code() & 8) != 0) band(result, oriented(key.side(), 3.8, 3.8, 2.3, 12.2, 12.2, 2.85), "filter");
        return List.copyOf(result);
    }

    private static void band(List<BakedQuad> result, AABB box, String mark) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
              .apply(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "block/visual/fitting_" + mark));
        var bakery = new FaceBakery();
        for (var face : Direction.values()) {
            float[] extent = uv(box, face);
            // Run the etched markings along the long edge on all six installation faces.
            int rotation = extent[2] - extent[0] < extent[3] - extent[1] ? 90 : 0;
            result.add(bakeFace(bakery, box, face, sprite, new BlockFaceUV(new float[]{0,0,16,16}, rotation)));
        }
    }

    private static AABB oriented(Direction direction, double x0, double y0, double z0, double x1, double y1, double z1) {
        if (direction.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            double previous = z0;
            z0 = 16 - z1;
            z1 = 16 - previous;
        }
        return switch (direction.getAxis()) {
            case X -> new AABB(z0, y0, x0, z1, y1, x1);
            case Y -> new AABB(x0, z0, y0, x1, z1, y1);
            case Z -> new AABB(x0, y0, z0, x1, y1, z1);
        };
    }

    private static List<BakedQuad> create(Key key, DuctCoverSkin skin) {
        var result = new ArrayList<BakedQuad>();
        var bakery = new FaceBakery();
        for (AABB box : DuctCoverGeometry.boxes(key.side, key.opening)) {
            for (var face : Direction.values()) {
                var template = bakeFace(bakery, box, face, skin.particle, new BlockFaceUV(uv(box, face), 0));
                skin.paint(template, key.side, key.layer, result::add);
            }
        }
        return List.copyOf(result);
    }

    private static BakedQuad bakeFace(FaceBakery bakery, AABB box, Direction face, TextureAtlasSprite sprite, BlockFaceUV uv) {
        return bakery.bakeQuad(new Vector3f((float) box.minX, (float) box.minY, (float) box.minZ),
              new Vector3f((float) box.maxX, (float) box.maxY, (float) box.maxZ),
              new BlockElementFace(null, -1, "", uv), sprite, face, BlockModelRotation.X0_Y0, null, true);
    }

    private static float[] uv(AABB b, Direction face) {
        double[] coords = switch (face) {
            case DOWN -> new double[]{b.minX, 16 - b.maxZ, b.maxX, 16 - b.minZ};
            case UP -> new double[]{b.minX, b.minZ, b.maxX, b.maxZ};
            case NORTH -> new double[]{16 - b.maxX, 16 - b.maxY, 16 - b.minX, 16 - b.minY};
            case SOUTH -> new double[]{b.minX, 16 - b.maxY, b.maxX, 16 - b.minY};
            case WEST -> new double[]{b.minZ, 16 - b.maxY, b.maxZ, 16 - b.minY};
            case EAST -> new double[]{16 - b.maxZ, 16 - b.maxY, 16 - b.minZ, 16 - b.minY};
        };
        return new float[]{(float) coords[0], (float) coords[1], (float) coords[2], (float) coords[3]};
    }
}
