package dev.mekenthalpy.client;

import com.mojang.logging.LogUtils;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** Client-only optional waypoint bridges. No external map is needed for local navigation. */
final class ProspectorWaypoints {
    private static final Set<String> WARNED = new HashSet<>();

    private ProspectorWaypoints() {}

    static int add(ResourceKey<Level> dimension, BlockPos pos, String label, int color) {
        int mapped = 0;
        for (String id : List.of("xaerominimap", "journeymap", "ftbchunks")) {
            if (!ModList.get().isLoaded(id)) continue;
            try {
                boolean added = switch (id) {
                    case "xaerominimap" -> xaero(pos, label);
                    case "journeymap" -> journey(dimension, pos, label, color);
                    default -> ftb(dimension, pos, label, color);
                };
                if (added) mapped++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                if (WARNED.add(id)) LogUtils.getLogger().warn("Could not set a local prospector waypoint in {}", id, ex);
            }
        }
        return mapped;
    }

    private static boolean xaero(BlockPos pos, String label) throws ReflectiveOperationException {
        var root = Class.forName("xaero.common.XaeroMinimapSession").getMethod("getCurrentSession").invoke(null);
        if (root == null) return false;
        var processor = root.getClass().getMethod("getMinimapProcessor").invoke(root);
        var session = processor.getClass().getMethod("getSession").invoke(processor);
        var manager = session.getClass().getMethod("getWorldManager").invoke(session);
        var world = manager.getClass().getMethod("getCurrentWorld").invoke(manager);
        if (world == null) return false;
        var set = world.getClass().getMethod("getCurrentWaypointSet").invoke(world);
        var type = Class.forName("xaero.common.minimap.waypoints.Waypoint");
        for (var point : (Iterable<?>) set.getClass().getMethod("getWaypoints").invoke(set)) {
            if (same(type, point, pos, label)) return true;
        }
        var marker = type.getConstructor(int.class, int.class, int.class, String.class, String.class, int.class)
                .newInstance(pos.getX(), pos.getY(), pos.getZ(), label, "M", 3);
        set.getClass().getMethod("add", type).invoke(set, marker);
        var io = session.getClass().getMethod("getWorldManagerIO").invoke(session);
        io.getClass().getMethod("saveWorld", Class.forName("xaero.hud.minimap.world.MinimapWorld")).invoke(io, world);
        return true;
    }

    private static boolean journey(ResourceKey<Level> dimension, BlockPos pos, String label, int color) throws ReflectiveOperationException {
        var api = Class.forName("journeymap.api.client.impl.ClientAPI").getField("INSTANCE").get(null);
        var type = Class.forName("journeymap.api.v2.common.waypoint.Waypoint");
        for (var marker : (Collection<?>) api.getClass().getMethod("getAllWaypoints", ResourceKey.class).invoke(api, dimension)) {
            if (same(type, marker, pos, label)) return true;
        }
        var factory = Class.forName("journeymap.api.v2.common.waypoint.WaypointFactory");
        var marker = factory.getMethod("createClientWaypoint", String.class, BlockPos.class, ResourceKey.class, boolean.class)
                .invoke(null, "mekenthalpy", pos, dimension, true);
        type.getMethod("setName", String.class).invoke(marker, label);
        type.getMethod("setColor", int.class).invoke(marker, color & 0xFFFFFF);
        api.getClass().getMethod("addWaypoint", String.class, type).invoke(api, "mekenthalpy", marker);
        return true;
    }

    private static boolean same(Class<?> type, Object marker, BlockPos pos, String label) throws ReflectiveOperationException {
        return label.equals(type.getMethod("getName").invoke(marker))
                && (int) type.getMethod("getX").invoke(marker) == pos.getX()
                && (int) type.getMethod("getZ").invoke(marker) == pos.getZ();
    }

    private static boolean ftb(ResourceKey<Level> dimension, BlockPos pos, String label, int color) throws ReflectiveOperationException {
        var api = Class.forName("dev.ftb.mods.ftbchunks.api.FTBChunksAPI").getMethod("clientApi").invoke(null);
        var manager = (Optional<?>) Class.forName("dev.ftb.mods.ftbchunks.api.client.FTBChunksClientAPI")
                .getMethod("getWaypointManager", ResourceKey.class).invoke(api, dimension);
        if (manager.isEmpty()) return false;
        var type = Class.forName("dev.ftb.mods.ftbchunks.api.client.waypoint.WaypointManager");
        var waypoint = Class.forName("dev.ftb.mods.ftbchunks.api.client.waypoint.Waypoint");
        for (var point : (Collection<?>) type.getMethod("getAllWaypoints").invoke(manager.get())) {
            if (label.equals(waypoint.getMethod("getName").invoke(point)) && pos.equals(waypoint.getMethod("getPos").invoke(point))) return true;
        }
        var marker = type.getMethod("addWaypointAt", BlockPos.class, String.class).invoke(manager.get(), pos, label);
        waypoint.getMethod("setColor", int.class).invoke(marker, color & 0xFFFFFF);
        // Ask the map's own save queue to flush a new local marker even if the user immediately leaves the world.
        var map = Class.forName("dev.ftb.mods.ftbchunks.client.map.MapDimension");
        var current = (Optional<?>) map.getMethod("getCurrent").invoke(null);
        if (current.isPresent()) map.getMethod("saveIfChanged").invoke(current.get());
        return true;
    }
}
