package dev.mekenthalpy.miner;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Sync only active public recipes. No coordinates, tokens, random seeds, remaining amounts or owner information. */
public final class VeinCatalogue {
    private static final int PAGE_SIZE = 16;
    private static final List<Card> INCOMING = new ArrayList<>();
    private static volatile List<Card> client = List.of();
    private static Runnable refresh;

    private VeinCatalogue() {}

    public record Yield(ItemStack stack, boolean sample, double chance, boolean spoil, int min, int max, boolean associate) {
        public Yield(ItemStack stack, boolean sample, double chance, boolean spoil) {
            this(stack, sample, chance, spoil, stack.getCount(), stack.getCount(), false);
        }
    }

    public record Card(ResourceLocation id, String dimension, String name, boolean ie, boolean base, boolean silk,
                       int ticks, long energy, int multiplier, double fail, List<Yield> outputs) {
        private static Card read(RegistryFriendlyByteBuf buffer) {
            return new Card(buffer.readResourceLocation(), buffer.readUtf(), buffer.readUtf(), buffer.readBoolean(),
                    buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt(), buffer.readVarLong(), buffer.readVarInt(), buffer.readDouble(),
                    buffer.readList(b -> new Yield(ItemStack.STREAM_CODEC.decode(buffer), b.readBoolean(), b.readDouble(), b.readBoolean(),
                            b.readVarInt(), b.readVarInt(), b.readBoolean())));
        }

        private void write(RegistryFriendlyByteBuf buffer) {
            buffer.writeResourceLocation(id);
            buffer.writeUtf(dimension);
            buffer.writeUtf(name);
            buffer.writeBoolean(ie);
            buffer.writeBoolean(base);
            buffer.writeBoolean(silk);
            buffer.writeVarInt(ticks);
            buffer.writeVarLong(energy);
            buffer.writeVarInt(multiplier);
            buffer.writeDouble(fail);
            buffer.writeCollection(outputs, (b, product) -> {
                ItemStack.STREAM_CODEC.encode(buffer, product.stack);
                b.writeBoolean(product.sample);
                b.writeDouble(product.chance);
                b.writeBoolean(product.spoil);
                b.writeVarInt(product.min);
                b.writeVarInt(product.max);
                b.writeBoolean(product.associate);
            });
        }
    }

    public static List<Card> list(MinecraftServer server) {
        List<Card> recipes = new ArrayList<>();
        boolean coveredIE = false;
        for (var world : server.getAllLevels()) {
            var rules = VeinRules.get(world);
            var zone = rules.zone(world);
            if (zone == null) continue;
            var providers = VeinSources.available(world, zone);
            if (providers.contains(VeinSources.IE)) {
                var price = rules.cost(zone.ieCost());
                if (!coveredIE && price != null) {
                    recipes.addAll(ImmersiveVeins.recipes(world, price));
                    coveredIE = true;
                }
            }
            if (!providers.contains(VeinSources.MKE)) continue;
            var base = rules.available(zone).stream().filter(VeinRules.Vein::base)
                    .max(Comparator.comparingInt(VeinRules.Vein::priority)).orElse(null);
            for (var v : rules.available(zone)) {
                if (v.base() && v != base) continue;
                var price = rules.cost(v.costId());
                var products = rules.products(v);
                int rich = v.base() || zone.richCapacity() == 0 ? 1 : zone.richMultiplier();
                var candidates = rules.associates(v);
                var profile = rules.profile(v);
                for (boolean silk : new boolean[]{false, true}) {
                    if (silk && (products.stream().noneMatch(VeinRules.Product::canSilk) && candidates.stream().noneMatch(VeinRules.Product::canSilk)
                            || price.joules() > Long.MAX_VALUE / price.silkMultiplier())) continue;
                    var outputs = new ArrayList<Yield>();
                    for (var product : products) {
                        var item = product.result(silk).stack();
                        var range = profile == null || product.sample() ? VeinVariation.Range.fixed(item.getCount()) : profile.catalogueRange(item.getCount());
                        outputs.add(new Yield(item, product.sample(), 1, false, range.min(), range.max(), false));
                    }
                    for (var option : candidates) {
                        var item = option.result(silk).stack();
                        outputs.add(new Yield(item, option.sample(), 1, false, item.getCount(), item.getCount(), true));
                    }
                    long energy = silk ? price.joules() * price.silkMultiplier() : price.joules();
                    recipes.add(new Card(v.id(), zone.dimension().toString(), v.name(), false, v.base(), silk,
                            price.displayTicks(), energy, rich, 0, outputs));
                }
            }
        }
        recipes.sort(Comparator.comparing(Card::dimension).thenComparing(Card::id));
        return List.copyOf(recipes);
    }

    public static List<Card> client() {
        return client;
    }

    public static void onChange(Runnable listener) {
        refresh = listener;
    }

    public static void clearClient() {
        VeinWheel.clearClient();
        INCOMING.clear();
        client = List.of();
        refresh = null;
    }

    static void network(RegisterPayloadHandlersEvent event) {
        event.registrar("4").playToClient(Page.TYPE, Page.CODEC, (packet, context) -> {
            if (packet.first) INCOMING.clear();
            INCOMING.addAll(packet.cards);
            if (packet.last) {
                var next = List.copyOf(INCOMING);
                INCOMING.clear();
                client = next;
                if (refresh != null) refresh.run();
            }
        });
    }

    static void sync(OnDatapackSyncEvent event) {
        var players = event.getRelevantPlayers().filter(player -> player.connection.hasChannel(Page.TYPE)).toList();
        if (players.isEmpty()) return;
        var cards = list(players.getFirst().serverLevel().getServer());
        for (int start = 0; start == 0 || start < cards.size(); start += PAGE_SIZE) {
            int end = Math.min(cards.size(), start + PAGE_SIZE);
            var packet = new Page(start == 0, end == cards.size(), cards.subList(start, end));
            for (var player : players) PacketDistributor.sendToPlayer(player, packet);
        }
    }

    private record Page(boolean first, boolean last, List<Card> cards) implements CustomPacketPayload {
        private static final Type<Page> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "vein_catalogue"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Page> CODEC = StreamCodec.of((buffer, value) -> {
            buffer.writeBoolean(value.first);
            buffer.writeBoolean(value.last);
            buffer.writeCollection(value.cards, (b, card) -> card.write(buffer));
        }, buffer -> new Page(buffer.readBoolean(), buffer.readBoolean(), buffer.readList(b -> Card.read(buffer))));

        @Override
        public Type<Page> type() { return TYPE; }
    }
}
