package dev.mekenthalpy.duct;

import dev.mekenthalpy.duct.Ducts.Medium;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** Only topology is shared. Inventories, fluids and power never live in the graph. */
final class DuctNetwork {
    private static final int MAX_NODES = 4096;
    private static final Direction[] SIDES = Direction.values();
    private final List<Port> ends = new ArrayList<>();
    private final List<List<Port>> destinations = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    private final int[] next = new int[3];
    private int nextSource;
    boolean valid = true;
    boolean cryoOnly = true;

    record Port(DuctTile node, Direction side, BlockPos pos, Medium channel) {
        Object handler() { return node.handler(side, channel); }
    }

    static DuctNetwork of(DuctTile start) {
        return of(start, start.medium);
    }

    static DuctNetwork of(DuctTile start, Medium channel) {
        var cached = start.networks[channel.ordinal()];
        if (cached != null && cached.valid) return cached;
        DuctNetwork graph = new DuctNetwork();
        var queue = new ArrayDeque<DuctTile>();
        var seen = new HashSet<DuctTile>();
        Level level = start.getLevel();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            DuctTile node = queue.removeFirst();
            graph.cryoOnly &= node.cryo();
            for (Direction side : SIDES) {
                if (node.closed(side)) continue;
                var pos = node.getBlockPos().relative(side);
                if (!level.isLoaded(pos)) continue;
                if (level.getBlockEntity(pos) instanceof DuctTile other) {
                    if (other.carries(channel) && !other.closed(side.getOpposite()) && !other.isRemoved() && seen.add(other)) {
                        if (seen.size() > MAX_NODES) {
                            // Fail closed. Never cache a partial component after a split.
                            graph.valid = false;
                            return graph;
                        }
                        queue.add(other);
                    }
                } else if (!level.isEmptyBlock(pos)) {
                    Port port = new Port(node, side, pos, channel);
                    graph.ends.add(port);
                    graph.destinations.get(node.priority(side, channel)).add(port);
                }
            }
        }
        for (DuctTile node : seen) node.networks[channel.ordinal()] = graph;
        return graph;
    }

    // Try the next endpoint first after a successful transfer. Simulations never move the cursor.
    int route(BlockPos origin, DuctTile.Cargo cargo, boolean simulate) {
        for (int tier = 0; tier < destinations.size(); tier++) {
            List<Port> group = destinations.get(tier);
            int size = group.size();
            for (int i = 0; i < size && valid; i++) {
                int index = (next[tier] + i) % size;
                Port port = group.get(index);
                if (port.pos.equals(origin) || !port.node.output(port.side, cargo)) continue;
                int sent = port.node.send(port, cargo, simulate);
                if (sent > 0) {
                    if (!simulate) next[tier] = (index + 1) % size;
                    return sent;
                }
            }
        }
        return 0;
    }

    void retrieve(DuctTile receiver, Port destination, int amount) {
        int size = ends.size();
        for (int i = 0; i < size && valid; i++) {
            int index = (nextSource + i) % size;
            Port source = ends.get(index);
            if (source.pos.equals(destination.pos) || !source.node.source(source.side, source.channel)) continue;
            if (receiver.pull(source, destination, amount)) {
                nextSource = (index + 1) % size;
                return;
            }
        }
    }
}
