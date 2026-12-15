package dev.mekenthalpy.miner;

import dev.mekenthalpy.miner.ProspectorSurvey.Cell;
import dev.mekenthalpy.miner.ProspectorSurvey.Output;
import dev.mekenthalpy.miner.ProspectorSurvey.Part;
import dev.mekenthalpy.miner.ProspectorSurvey.Trace;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import static dev.mekenthalpy.miner.ProspectorSurvey.SPAN;

/** Project existing IE deposits onto the instrument. No world generation, ore draws or IE column-cache writes. */
final class ImmersiveSurvey {
    record Body(int x, int z, int radius, @Nullable ResourceLocation id, long remaining, List<Output> ores, boolean blocked) {
        double saturation(int px, int pz) {
            long dx = (long) px - x, dz = (long) pz - z;
            return 1 - (dx * dx + dz * dz) / ((double) radius * radius);
        }

        String identity() {
            return id + "@" + x + "," + z + "/" + radius;
        }
    }

    private final int left, top, span;
    private final BlockPos origin;
    private final Map<Body, Integer> indices = new IdentityHashMap<>();
    private final List<Body> visible = new ArrayList<>();
    private final List<Body>[] buckets;
    private int cursor;

    @SuppressWarnings("unchecked")
    ImmersiveSurvey(ServerLevel world, BlockPos origin, int size, int width) {
        this.origin = origin;
        left = (Math.floorDiv(origin.getX(), width) - size / 2) * width;
        top = (Math.floorDiv(origin.getZ(), width) - size / 2) * width;
        span = size * width;
        buckets = new List[SPAN * SPAN];
        for (var body : ImmersiveVeins.bodies(world, left, top, span)) {
            int x0 = pixel(body.x - body.radius - left), x1 = pixel(body.x + body.radius - left);
            int z0 = pixel(body.z - body.radius - top), z1 = pixel(body.z + body.radius - top);
            for (int z = z0; z <= z1; z++) {
                for (int x = x0; x <= x1; x++) {
                    int index = z * SPAN + x;
                    if (buckets[index] == null) buckets[index] = new ArrayList<>(2);
                    buckets[index].add(body);
                }
            }
        }
    }

    private int pixel(int offset) {
        return Math.clamp(Math.floorDiv((long) offset * SPAN + SPAN / 2, span), 0, SPAN - 1);
    }

    // Inclusive block range whose block centres fall in this pixel. Small surveys can have
    // more pixels than blocks, so those pixels share the same nearest real column.
    private int low(int p) {
        return Math.ceilDiv(p * span - SPAN / 2, SPAN);
    }

    // Sample both ends of the actual scan interval. A neighbouring deposit can touch
    // only the first/last block of a pixel already occupied by a larger mineral body.
    private int sample(int pixel) {
        if (pixel == 0) return 0;
        if (pixel == SPAN - 1) return span - 1;
        return (2 * pixel + 1) * span / (2 * SPAN);
    }

    private BlockPos column(int index, List<Body> bodies) {
        int x = index % SPAN, z = index / SPAN;
        int cx = left + sample(x);
        int cz = top + sample(z);
        if (x == pixel(origin.getX() - left) && z == pixel(origin.getZ() - top)) {
            cx = origin.getX();
            cz = origin.getZ();
        }
        // For a narrow seam or a partial edge pixel, keep a reachable column in the pixel
        // even when its midpoint missed. Never snap across a pixel into another deposit.
        BlockPos edge = null;
        double best = 0;
        for (var body : bodies) {
            if (body.id == null) continue;
            if (body.saturation(cx, cz) > 0) return new BlockPos(cx, origin.getY(), cz);
            if (span <= SPAN) continue;
            int px = Math.clamp(body.x, left + low(x), left + low(x + 1) - 1);
            int pz = Math.clamp(body.z, top + low(z), top + low(z + 1) - 1);
            double strength = body.saturation(px, pz);
            if (strength > best) {
                edge = new BlockPos(px, origin.getY(), pz);
                best = strength;
            }
        }
        return edge;
    }

    boolean step(ServerPlayer player, List<Cell> cells, List<Trace> traces) {
        int budget = 512, newBodies = cells.size();
        while (cursor < buckets.length && budget > 0 && cells.size() - newBodies < 64) {
            int pixel = cursor++;
            var nearby = buckets[pixel];
            buckets[pixel] = null;
            if (nearby == null) continue;
            var point = column(pixel, nearby);
            if (point == null) continue;
            budget--;
            if (!VirtualMining.allowed(player.serverLevel(), point, player.getUUID(), false)) continue;
            double total = 0;
            boolean denied = false;
            for (var body : nearby) {
                double signal = body.saturation(point.getX(), point.getZ());
                if (signal <= 0) continue;
                if (body.blocked) denied = true;
                total += signal;
            }
            if (denied || total == 0) continue;
            // IE 12.x truncates each weight before discarding missing recipes. Exhausted
            // members remain in the wheel's draw pool and must still contribute their share.
            var parts = new ArrayList<Part>(nearby.size());
            for (var body : nearby) {
                double signal = body.saturation(point.getX(), point.getZ());
                if (body.id == null || signal <= 0) continue;
                int key = indices.computeIfAbsent(body, b -> {
                    visible.add(b);
                    cells.add(new Cell(point, b.id, b.id.getPath(), 0, b.remaining, b.ores, List.of()));
                    return cells.size() - 1;
                });
                parts.add(new Part(key, (int) (signal / total * 1000), (int) (signal * 255)));
            }
            if (!parts.isEmpty()) traces.add(new Trace(pixel, point, List.copyOf(parts)));
        }
        return cursor == buckets.length;
    }

    // Check the physical identities too. Replacing a deposit with another of the same
    // mineral must not redirect a pending remote bind silently.
    boolean matches(ServerPlayer player, Trace trace, Cell snapshot) {
        if (!VirtualMining.allowed(player.serverLevel(), trace.point(), player.getUUID(), false)) return false;
        var current = ImmersiveVeins.query(player.serverLevel(), trace.point());
        if (current == null || current.remaining() == 0 || !VeinSources.allowedDrops(current)) return false;
        var identity = trace.parts().stream().map(part -> visible.get(part.body()).identity()).sorted().collect(Collectors.joining(";"));
        if (!identity.equals(current.fingerprint()) || current.minerals().size() != snapshot.shares().size()) return false;
        for (int i = 0; i < current.minerals().size(); i++) {
            var actual = current.minerals().get(i);
            var expected = snapshot.shares().get(i);
            if (!actual.id().equals(expected.id()) || actual.weight() != expected.weight()
                    || (actual.remaining() == 0) != (expected.remaining() == 0)) return false;
        }
        return true;
    }
}
