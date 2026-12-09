package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.machine.WorkArea;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.registries.MekanismItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class EngineeringVision {
    public static final int RANGE = 16;
    public static final int REFRESH_INTERVAL = 10;
    private static final int MAX_DEVICES = 64;
    private static final Map<ServerPlayer, Integer> lastScan = new WeakHashMap<>();
    private static ClientSnapshot clientSnapshot;

    private EngineeringVision() {
    }

    public static void register(IEventBus bus) {
        bus.addListener(EngineeringVision::registerPackets);
    }

    private static void registerPackets(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional()
                .playToServer(Request.TYPE, StreamCodec.unit(Request.INSTANCE), EngineeringVision::reply)
                .playToClient(Snapshot.TYPE, Snapshot.CODEC, (snapshot, context) ->
                        clientSnapshot = new ClientSnapshot(snapshot, context.player().level().getGameTime()));
    }

    private static void reply(Request request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !canInspect(player) || !player.connection.hasChannel(Snapshot.TYPE)) {
            return;
        }
        int now = player.serverLevel().getServer().getTickCount();
        Integer previous = lastScan.get(player);
        if (previous == null || now - previous >= REFRESH_INTERVAL - 2) {
            lastScan.put(player, now);
            PacketDistributor.sendToPlayer(player, inspect(player));
        }
    }

    public static boolean canInspect(Player player) {
        return player.isAlive() && !player.isSpectator()
                && (player.getMainHandItem().is(MekanismItems.CONFIGURATOR.get()) || player.getOffhandItem().is(MekanismItems.CONFIGURATOR.get()));
    }

    public static Snapshot inspect(ServerPlayer player) {
        var world = player.serverLevel();
        if (!canInspect(player)) {
            return new Snapshot(world.dimension().location(), List.of());
        }
        var center = player.blockPosition();
        var first = new ChunkPos(center.offset(-RANGE, 0, -RANGE));
        var last = new ChunkPos(center.offset(RANGE, 0, RANGE));
        var candidates = new ArrayList<TileEntityMekanism>();
        for (int x = first.x; x <= last.x; x++) {
            for (int z = first.z; z <= last.z; z++) {
                var chunk = world.getChunkSource().getChunkNow(x, z);
                if (chunk == null) {
                    continue;
                }
                for (var tile : chunk.getBlockEntities().values()) {
                    if (tile instanceof TileEntityMekanism device && device instanceof MachineUpgrades.RadialHost
                            && !device.isRemoved() && center.distSqr(device.getBlockPos()) <= RANGE * RANGE
                            && IBlockSecurityUtils.INSTANCE.canAccess(player, world, device.getBlockPos(), device)) {
                        candidates.add(device);
                    }
                }
            }
        }
        var entries = candidates.stream().sorted(Comparator.comparingDouble((TileEntityMekanism tile) -> center.distSqr(tile.getBlockPos()))
                .thenComparingLong(tile -> tile.getBlockPos().asLong())).limit(MAX_DEVICES).map(tile -> {
                    var area = ((MachineUpgrades.RadialHost) tile).workArea(MachineUpgrades.stats(tile).areaRadiusBonus());
                    return new DeviceArea(tile.getBlockPos(), area.min(), area.max());
                }).toList();
        return new Snapshot(world.dimension().location(), entries);
    }

    public static ClientSnapshot lastSnapshot() {
        return clientSnapshot;
    }

    public static void clearSnapshot() {
        clientSnapshot = null;
    }

    public enum Request implements CustomPacketPayload {
        INSTANCE;

        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "inspect_work_areas"));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    public record DeviceArea(BlockPos device, BlockPos min, BlockPos max) {
        private static final StreamCodec<ByteBuf, DeviceArea> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, DeviceArea::device, BlockPos.STREAM_CODEC, DeviceArea::min,
                BlockPos.STREAM_CODEC, DeviceArea::max, DeviceArea::new);

        public WorkArea area() {
            return new WorkArea(min, max);
        }
    }

    public record Snapshot(ResourceLocation dimension, List<DeviceArea> devices) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "work_areas"));
        private static final StreamCodec<ByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Snapshot::dimension,
                DeviceArea.CODEC.apply(ByteBufCodecs.list(MAX_DEVICES)), Snapshot::devices, Snapshot::new);

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }

    public record ClientSnapshot(Snapshot snapshot, long receivedAt) {
    }
}
