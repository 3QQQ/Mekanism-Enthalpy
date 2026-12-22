package dev.mekenthalpy.transit;

import dev.mekenthalpy.transit.Transit.Device;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Search on selection and arrival only. The passenger never occupies a solid tube or an unloaded chunk. */
final class PassengerRoutes {
    private static final int LIMIT = 2048;
    private static final Direction[] SIDES = Direction.values();
    private record Step(BlockPos pos, int time, int length) {}
    private record Stop(TransitTile terminal, int time, int length) {
        int fare() { return 1000 + 100 * length; }
    }
    private record Boarding(UUID passenger, UUID target, long due, int time, int length) {}
    record Destination(UUID identity, String label, int time, int fare) {}
    private final Map<ServerPlayer, UUID> selected = new WeakHashMap<>();
    private Boarding boarding;

    List<Destination> destinations(ServerLevel level, TransitTile station) {
        return search(level, station).stream().limit(2048)
              .map(stop -> new Destination(stop.terminal.identity(), stop.terminal.label(), stop.time, stop.fare())).toList();
    }

    boolean begin(ServerLevel level, TransitTile station, ServerPlayer player, Destination destination) {
        if (boarding != null) {
            tell(player, "busy");
            return false;
        }
        for (var stop : search(level, station)) {
            if (!destination.identity().equals(stop.terminal.identity()) || destination.time() != stop.time
                  || destination.fare() != stop.fare()) continue;
            if (!canBoard(level, station, stop, player)) return false;
            boarding = new Boarding(player.getUUID(), stop.terminal.identity(), level.getGameTime() + stop.time, stop.time, stop.length);
            tell(player, "boarding", stop.terminal.label(), stop.time);
            return true;
        }
        tell(player, "cancelled");
        return false;
    }

    int tripState(ServerPlayer player) {
        if (boarding == null) return 0;
        return player.getUUID().equals(boarding.passenger) ? 2 : 1;
    }

    boolean cancel(ServerPlayer player) {
        if (boarding == null || !player.getUUID().equals(boarding.passenger)) return false;
        boarding = null;
        tell(player, "cancelled");
        return true;
    }

    boolean available(ServerLevel level, TransitTile station, ServerPlayer player) {
        return near(level, station, player);
    }

    private List<Stop> search(ServerLevel level, TransitTile start) {
        Map<BlockPos, Integer> best = new HashMap<>();
        Map<BlockPos, Stop> stops = new HashMap<>();
        var queue = new PriorityQueue<>(Comparator.comparingInt(Step::time).thenComparing(Step::pos));
        BlockPos origin = start.getBlockPos();
        queue.add(new Step(origin, 0, 0));
        best.put(origin, 0);
        while (!queue.isEmpty()) {
            Step step = queue.remove();
            if (step.time != best.get(step.pos)) continue;
            for (var side : SIDES) {
                var pos = step.pos.relative(side);
                if (pos.equals(origin) || !level.isLoaded(pos)) continue;
                var state = level.getBlockState(pos);
                if (state.getBlock() instanceof TravelPipe pipe) {
                    int time = step.time + (pipe.express ? 1 : 4);
                    if (time < best.getOrDefault(pos, Integer.MAX_VALUE)) {
                        best.put(pos, time);
                        if (best.size() > LIMIT + 1) return List.of();
                        queue.add(new Step(pos, time, step.length + 1));
                    }
                } else if (step.length > 0 && state.is(Device.STATION.block()) && !stops.containsKey(pos)
                      && level.getBlockEntity(pos) instanceof TransitTile end && start.sameOwner(end)) {
                    stops.put(pos, new Stop(end, 4 + step.time, step.length));
                }
            }
        }
        var result = new ArrayList<>(stops.values());
        result.sort(Comparator.comparingInt(Stop::time).thenComparing(s -> s.terminal.getBlockPos()));
        return result;
    }

    void use(ServerLevel level, TransitTile station, ServerPlayer player) {
        if (boarding != null) {
            if (player.getUUID().equals(boarding.passenger)) {
                boarding = null;
                tell(player, "cancelled");
            } else tell(player, "busy");
            return;
        }
        var stops = search(level, station);
        if (stops.isEmpty()) {
            selected.remove(player);
            tell(player, "no_route");
            return;
        }
        int choice = -1;
        for (int i = 0; i < stops.size(); i++) {
            if (Objects.equals(stops.get(i).terminal.identity(), selected.get(player))) choice = i;
        }
        if (!player.isShiftKeyDown() || choice < 0) {
            choice = (choice + 1) % stops.size();
            var stop = stops.get(choice);
            selected.put(player, stop.terminal.identity());
            tell(player, "select", choice + 1, stops.size(), stop.terminal.label(),
                  mekanism.common.util.text.EnergyDisplay.of(stop.fare()).getTextComponent(), stop.time);
            return;
        }
        var target = stops.get(choice);
        if (!canBoard(level, station, target, player)) return;
        boarding = new Boarding(player.getUUID(), target.terminal.identity(), level.getGameTime() + target.time, target.time, target.length);
        tell(player, "boarding", target.terminal.label(), target.time);
    }

    private static boolean canBoard(ServerLevel level, TransitTile source, Stop stop, ServerPlayer player) {
        if (!near(level, source, player) || source.disabled() || stop.terminal.disabled()
              || !stop.terminal.safeLanding(player)) {
            tell(player, "blocked");
            return false;
        }
        if (!source.hasPower(stop.fare())) {
            tell(player, "unpowered", source.stored());
            return false;
        }
        return true;
    }

    private static boolean near(ServerLevel level, TransitTile station, ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator() && !player.isPassenger() && !player.isVehicle()
              && player.level() == level && player.distanceToSqr(station.getBlockPos().getCenter()) <= 16
              && level.mayInteract(player, station.getBlockPos());
    }

    void tick(ServerLevel level, TransitTile station) {
        var ride = boarding;
        if (ride == null) return;
        var player = level.getServer().getPlayerList().getPlayer(ride.passenger);
        if (!near(level, station, player) || station.disabled()) {
            boarding = null;
            if (player != null) tell(player, "cancelled");
            return;
        }
        if (level.getGameTime() < ride.due) return;
        boarding = null;
        for (var stop : search(level, station)) {
            if (stop.terminal.identity().equals(ride.target) && stop.time == ride.time && stop.length == ride.length) {
                if (canBoard(level, station, stop, player)) {
                    if (station.move(player, stop.terminal, stop.fare())) tell(player, "arrived", stop.terminal.label());
                    else tell(player, "blocked");
                }
                return;
            }
        }
        tell(player, "cancelled");
    }

    private static void tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Transit.text(key, args), true);
    }
}
