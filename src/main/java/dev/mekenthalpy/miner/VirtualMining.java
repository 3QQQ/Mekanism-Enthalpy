package dev.mekenthalpy.miner;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.MachineAugmentControl;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class VirtualMining {
    private static final Map<String, List<VirtualMiner>> READY = new LinkedHashMap<>();
    private static final Map<String, Integer> ROTATION = new LinkedHashMap<>();
    private VirtualMining() {}

    public static void register(IEventBus bus) {
        bus.addListener(VirtualMining::network);
        bus.addListener(VeinCatalogue::network);
        VeinWheel.register(bus);
        ProspectorSurvey.register(bus);
        NeoForge.EVENT_BUS.addListener(VeinCatalogue::sync);
        NeoForge.EVENT_BUS.addListener(VeinRules::listen);
        NeoForge.EVENT_BUS.addListener(VirtualMining::finishTick);
        NeoForge.EVENT_BUS.addListener(VirtualMining::stop);
    }

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable("miner.mekenthalpy." + key, args);
    }

    public static Component mineralName(ResourceLocation id) {
        return Component.translatableWithFallback("desc.immersiveengineering.info.mineral." +
                id.getPath().substring(id.getPath().lastIndexOf('/') + 1), id.getPath());
    }

    static boolean allowed(ServerLevel level, BlockPos pos, UUID owner, boolean remote) {
        if (owner == null || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var actor = level.getServer().getPlayerList().getPlayer(owner);
        if (actor == null) actor = FakePlayerFactory.get(level, new GameProfile(owner, "[MKE Miner]"));
        return level.mayInteract(actor, pos) && !NeoForge.EVENT_BUS.post(new VeinAccessEvent(level, pos, owner, remote)).isCanceled();
    }

    // The last payment and the shared debit happen on the server thread, after all machines had a turn.
    static void ready(String key, VirtualMiner machine) {
        READY.computeIfAbsent(key, unused -> new ArrayList<>()).add(machine);
    }

    private static void finishTick(ServerTickEvent.Post event) {
        if (READY.isEmpty()) return;
        try {
            for (var entry : READY.entrySet()) {
                var group = entry.getValue();
                int offset = 0;
                if (group.size() > 1) {
                    group.sort(Comparator.comparing(VirtualMiner::address));
                    offset = ROTATION.getOrDefault(entry.getKey(), 0) % group.size();
                    if (ROTATION.size() > 4096) ROTATION.clear();
                    ROTATION.put(entry.getKey(), offset + 1);
                }
                for (int i = 0; i < group.size(); i++) group.get((i + offset) % group.size()).complete();
            }
        } finally {
            READY.clear();
        }
    }

    private static void stop(ServerStoppedEvent event) {
        READY.clear();
        ROTATION.clear();
    }

    public enum Action { MODE, LAYER, SELECT, CALIBRATE, READ_CORE, DISCARD, SOURCE }

    public record Command(int menu, int action) implements CustomPacketPayload {
        private static final Type<Command> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "miner_control"));
        private static final StreamCodec<ByteBuf, Command> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Command::menu, ByteBufCodecs.VAR_INT, Command::action, Command::new);

        @Override
        public Type<Command> type() {
            return TYPE;
        }
    }

    private static void network(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToServer(Command.TYPE, Command.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) handle(player, packet);
        });
    }

    public static boolean handle(ServerPlayer player, Command packet) {
        var menu = MachineAugmentControl.usableMenu(player, packet.menu());
        if (menu == null || !(menu.getTileEntity() instanceof TileEntityDigitalMiner tile)
                || packet.action() < 0 || packet.action() >= Action.values().length) return false;
        // No target dimension, coordinates, output, quoted price or quantity comes from the client.
        return MinerBridge.of(tile).control(player, Action.values()[packet.action()]);
    }
}
