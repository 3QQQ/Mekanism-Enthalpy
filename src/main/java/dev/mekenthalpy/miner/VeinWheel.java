package dev.mekenthalpy.miner;

import java.util.ArrayList;
import java.util.List;
import mekanism.api.radial.RadialData;
import mekanism.api.radial.mode.IRadialMode;
import mekanism.api.text.EnumColor;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

/** Mekanism draws the wheel and sends its own hand-mode packet. Only the available slices need syncing. */
final class VeinWheel extends RadialData<VeinWheel.Option> {
    static final VeinWheel INSTANCE = new VeinWheel();
    private volatile List<Option> choices = List.of();

    private VeinWheel() {
        super(ResourceLocation.parse("mekenthalpy:vein_source"));
    }

    static VeinWheel forCard(List<ResourceLocation> bound) {
        var available = INSTANCE.choices;
        if (bound.isEmpty()) return INSTANCE;
        var merged = new ArrayList<>(available);
        for (var id : bound) {
            int number = VeinSources.number(id);
            if (number >= 0 && available.stream().noneMatch(option -> option.id().equals(id))) {
                merged.add(new Option(id, number));
            }
        }
        if (merged.size() == available.size()) return INSTANCE;
        var wheel = new VeinWheel();
        wheel.choices = List.copyOf(merged);
        return wheel;
    }

    record Option(ResourceLocation id, int number) implements IRadialMode {
        @Override
        public Component sliceName() {
            return VeinSources.title(id);
        }

        @Override
        public EnumColor color() {
            return id.equals(VeinSources.IE) ? EnumColor.ORANGE : EnumColor.AQUA;
        }

        @Override
        public ResourceLocation icon() {
            if (id.equals(VeinSources.IE) && ModList.get().isLoaded("immersiveengineering")) {
                return ResourceLocation.parse("immersiveengineering:textures/item/drillhead_steel.png");
            }
            return ResourceLocation.parse(id.equals(VeinSources.MKE) ? "mekenthalpy:textures/item/vein_resonator_augment.png"
                    : "mekenthalpy:textures/item/remote_vein_resonator_augment.png");
        }
    }

    @Override
    public List<Option> getModes() {
        return choices;
    }

    @Nullable
    Option selected(@Nullable ResourceLocation preference) {
        if (preference == null) return choices.isEmpty() ? null : choices.getFirst();
        return choices.stream().filter(mode -> mode.id().equals(preference)).findFirst().orElse(null);
    }

    @Override
    public int tryGetNetworkRepresentation(IRadialMode mode) {
        return mode instanceof Option option ? getNetworkRepresentation(option) : -1;
    }

    @Override
    public int getNetworkRepresentation(Option mode) {
        return mode.number();
    }

    @Nullable
    @Override
    public Option fromNetworkRepresentation(int number) {
        // The server never consults the last client's list, even on an integrated server.
        var id = VeinSources.registered(number);
        return id == null ? null : new Option(id, number);
    }

    static void clearClient() {
        INSTANCE.choices = List.of();
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent event) -> event.registrar("1").playToClient(Modes.TYPE, Modes.CODEC,
                (packet, context) -> INSTANCE.choices = List.copyOf(packet.choices())));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent event) -> event.getRelevantPlayers().forEach(VeinWheel::sync));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) sync(player);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) sync(player);
        });
    }

    private static void sync(ServerPlayer player) {
        if (!player.connection.hasChannel(Modes.TYPE)) return;
        var level = player.serverLevel();
        var zone = VeinRules.get(level).zone(level);
        List<Option> options = zone == null ? List.of() : VeinSources.available(level, zone).stream()
                .map(id -> new Option(id, VeinSources.number(id))).toList();
        PacketDistributor.sendToPlayer(player, new Modes(options));
    }

    private record Modes(List<Option> choices) implements CustomPacketPayload {
        private static final Type<Modes> TYPE = new Type<>(ResourceLocation.parse("mekenthalpy:vein_source_modes"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Modes> CODEC = StreamCodec.of(
                (buffer, message) -> buffer.writeCollection(message.choices(), (b, mode) -> {
                    b.writeResourceLocation(mode.id());
                    b.writeVarInt(mode.number());
                }), buffer -> new Modes(buffer.readList(b -> new Option(b.readResourceLocation(), b.readVarInt()))));

        @Override
        public Type<Modes> type() { return TYPE; }
    }
}
