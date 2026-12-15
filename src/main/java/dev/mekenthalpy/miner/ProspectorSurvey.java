package dev.mekenthalpy.miner;

import dev.mekenthalpy.item.EnthalpyItems;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

/** Positions, identities and permissions are resolved on the server. The client sends only a session key and index. */
public final class ProspectorSurvey {
    private static final Map<ServerPlayer, Session> ACTIVE = new WeakHashMap<>();
    private static volatile Result incoming;
    public static final int NEXT = -1;
    public static final int REFRESH = -2;
    public static final int CLOSE = -3;
    public static final int LAYER = -4;
    public static final String RESCAN = "scan_rescan";
    public static final String ENDED = "scan_ended";

    private ProspectorSurvey() {}

    public record Output(ResourceLocation item, int min, int max, boolean associate, boolean sample) {}

    public record Cell(BlockPos point, @Nullable ResourceLocation deposit, String label, int grade, long remaining,
                       List<Output> products, List<MineralShare> shares) {
        private static Cell read(RegistryFriendlyByteBuf b) {
            return new Cell(b.readBlockPos(), b.readNullable(buf -> buf.readResourceLocation()), b.readUtf(128), b.readVarInt(),
                    b.readVarLong(), b.readList(buf -> new Output(buf.readResourceLocation(), buf.readVarInt(), buf.readVarInt(),
                    buf.readBoolean(), buf.readBoolean())), b.readList(buf -> new MineralShare(buf.readResourceLocation(), buf.readVarInt(), buf.readVarLong())));
        }

        private void write(RegistryFriendlyByteBuf b) {
            b.writeBlockPos(point);
            b.writeNullable(deposit, (buf, id) -> buf.writeResourceLocation(id));
            b.writeUtf(label, 128);
            b.writeVarInt(grade);
            b.writeVarLong(remaining);
            b.writeCollection(products, (buf, row) -> {
                buf.writeResourceLocation(row.item);
                buf.writeVarInt(row.min);
                buf.writeVarInt(row.max);
                buf.writeBoolean(row.associate);
                buf.writeBoolean(row.sample);
            });
            b.writeCollection(shares, (buf, row) -> {
                buf.writeResourceLocation(row.id());
                buf.writeVarInt(row.weight());
                buf.writeVarLong(row.remaining());
            });
        }

        public boolean present() {
            return deposit != null;
        }
    }

    // Regional providers expose one target per cell. IE exposes one target per sampled
    // mineral column, referencing a palette of deposits so ore stacks are sent only once.
    public static final int SPAN = 168;

    public record Part(int body, int weight, int strength) {}

    public record Trace(int pixel, BlockPos point, List<Part> parts) {
        private static Trace read(RegistryFriendlyByteBuf b, BlockPos origin) {
            int pixel = b.readUnsignedShort();
            var point = origin.offset(b.readShort(), 0, b.readShort());
            int length = b.readVarInt();
            if (pixel >= SPAN * SPAN || length < 1 || length > SPAN * SPAN) throw new IllegalArgumentException("Invalid trace");
            var parts = new ArrayList<Part>(length);
            for (int i = 0; i < length; i++) {
                int body = b.readVarInt(), weight = b.readVarInt();
                if (body < 0 || body >= SPAN * SPAN || weight < 0 || weight > 1000) throw new IllegalArgumentException("Invalid deposit");
                parts.add(new Part(body, weight, b.readUnsignedByte()));
            }
            return new Trace(pixel, point, List.copyOf(parts));
        }

        private void write(RegistryFriendlyByteBuf b, BlockPos origin) {
            b.writeShort(pixel);
            // A 7 x 7 survey covers at most 14,336 blocks, all at the origin's height.
            b.writeShort(point.getX() - origin.getX());
            b.writeShort(point.getZ() - origin.getZ());
            b.writeCollection(parts, (buf, part) -> {
                buf.writeVarInt(part.body);
                buf.writeVarInt(part.weight);
                buf.writeByte(part.strength);
            });
        }

        public Cell resolve(List<Cell> bodies) {
            var shares = new LinkedHashMap<ResourceLocation, MineralShare>();
            var products = new LinkedHashSet<Output>();
            long total = 0;
            for (var part : parts) {
                var body = bodies.get(part.body);
                if (body.remaining != 0) products.addAll(body.products);
                total = total < 0 || body.remaining < 0 ? -1 : total + body.remaining;
                shares.merge(body.deposit, new MineralShare(body.deposit, part.weight, body.remaining),
                        (a, b) -> new MineralShare(a.id(), a.weight() + b.weight(),
                                a.remaining() < 0 || b.remaining() < 0 ? -1 : a.remaining() + b.remaining()));
            }
            var sorted = shares.values().stream().sorted(Comparator.comparingInt(MineralShare::weight)
                    .reversed().thenComparing(MineralShare::id)).toList();
            var id = sorted.getFirst().id();
            return new Cell(point, id, id.getPath(), 0, total, List.copyOf(products), sorted);
        }
    }

    public record Result(long key, ResourceLocation dimension, ResourceLocation source, BlockPos origin, int size, int width,
                         boolean switchable, boolean strict, boolean basic, List<Cell> cells, List<Trace> traces, boolean complete, boolean open,
                         String notice) implements CustomPacketPayload {
        public boolean projected() { return source.equals(VeinSources.IE); }

        public Cell target(int index) {
            return projected() ? traces.get(index).resolve(cells) : cells.get(index);
        }

        // The transport is ordered. IE pages append palette entries and new targets only.
        // An acknowledgement never re-sends a full 168 x 168 map.
        public Result append(Result page) {
            if (key != page.key || page.open) return page;
            boolean incremental = projected() && !"scan_unavailable".equals(page.notice);
            return new Result(key, dimension, source, origin, size, width, switchable, strict, basic,
                    incremental ? join(cells, page.cells) : page.cells, incremental ? join(traces, page.traces) : page.traces,
                    page.complete, open, page.notice);
        }

        private static <T> List<T> join(List<T> head, List<T> tail) {
            if (head.isEmpty()) return tail;
            if (tail.isEmpty()) return head;
            var combined = new ArrayList<T>(head.size() + tail.size());
            combined.addAll(head);
            combined.addAll(tail);
            return List.copyOf(combined);
        }

        static final Type<Result> TYPE = new Type<>(ResourceLocation.parse("mekenthalpy:survey_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of((b, r) -> {
            b.writeLong(r.key);
            b.writeResourceLocation(r.dimension);
            b.writeResourceLocation(r.source);
            b.writeBlockPos(r.origin);
            b.writeVarInt(r.size);
            b.writeVarInt(r.width);
            b.writeBoolean(r.switchable);
            b.writeBoolean(r.strict);
            b.writeBoolean(r.basic);
            b.writeVarInt(r.cells.size());
            for (var cell : r.cells) cell.write(b);
            b.writeVarInt(r.traces.size());
            for (var trace : r.traces) trace.write(b, r.origin);
            b.writeBoolean(r.complete);
            b.writeBoolean(r.open);
            b.writeUtf(r.notice, 64);
        }, b -> {
            long key = b.readLong();
            var dimension = b.readResourceLocation();
            var source = b.readResourceLocation();
            var origin = b.readBlockPos();
            int size = b.readVarInt(), width = b.readVarInt();
            boolean switchable = b.readBoolean(), strict = b.readBoolean(), basic = b.readBoolean();
            int count = b.readVarInt();
            if (size < 3 || size > 7 || count < 0 || count > (source.equals(VeinSources.IE) ? SPAN * SPAN : size * size) || width < 16 || width > 2048) throw new IllegalArgumentException("Invalid survey");
            var cells = new ArrayList<Cell>(count);
            for (int i = 0; i < count; i++) cells.add(Cell.read(b));
            int length = b.readVarInt();
            if (length < 0 || length > SPAN * SPAN || length > 0 && !source.equals(VeinSources.IE)) throw new IllegalArgumentException("Invalid coverage");
            var traces = new ArrayList<Trace>(length);
            for (int i = 0; i < length; i++) traces.add(Trace.read(b, origin));
            return new Result(key, dimension, source, origin, size, width, switchable, strict, basic, List.copyOf(cells),
                    List.copyOf(traces), b.readBoolean(), b.readBoolean(), b.readUtf(64));
        });

        @Override public Type<Result> type() { return TYPE; }
    }

    public record Request(long key, int action) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(ResourceLocation.parse("mekenthalpy:survey_request"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of((b, p) -> {
            b.writeLong(p.key);
            b.writeVarInt(p.action);
        }, b -> new Request(b.readLong(), b.readVarInt()));

        @Override public Type<Request> type() { return TYPE; }
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("3")
                .playToClient(Result.TYPE, Result.CODEC, (packet, context) -> {
                    var pending = incoming;
                    incoming = pending == null ? packet : pending.append(packet);
                })
                .playToServer(Request.TYPE, Request.CODEC, (packet, context) -> {
                    if (context.player() instanceof ServerPlayer player) handle(player, packet);
                }));
        NeoForge.EVENT_BUS.addListener(ProspectorSurvey::step);
    }

    public static @Nullable Result poll() {
        var result = incoming;
        incoming = null;
        return result;
    }

    private static final class Session {
        final long key = UUID.randomUUID().getLeastSignificantBits();
        final ServerLevel world;
        final VeinRules rules;
        final VeinRules.Zone zone;
        final ResourceLocation source;
        final BlockPos origin;
        final InteractionHand hand;
        final ItemStack instrument;
        final int size, width;
        final boolean multiple, basic;
        final long started;
        long lastRequest = -5;
        long expiredAt = -1;
        final List<Cell> cells = new ArrayList<>();
        final List<Trace> traces = new ArrayList<>();
        ImmersiveSurvey survey;
        int sentCells, sentTraces;
        boolean complete;

        Session(ServerPlayer player, InteractionHand hand, ResourceLocation source, boolean multiple, boolean basic) {
            this.hand = hand;
            this.source = source;
            this.multiple = multiple;
            this.basic = basic && VeinSources.MKE.equals(source);
            world = player.serverLevel();
            rules = VeinRules.get(world);
            zone = rules.zone(world);
            origin = player.blockPosition().immutable();
            instrument = player.getItemInHand(hand).copy();
            size = ProspectorItem.diameter(instrument);
            width = VeinLedger.get(world).width(zone);
            started = world.getGameTime();
        }

        boolean holding(ServerPlayer player) {
            return !player.isRemoved() && player.isAlive() && !player.isSpectator() && world == player.serverLevel()
                    && ItemStack.matches(instrument, player.getItemInHand(hand));
        }

        boolean stale(ServerPlayer player) {
            return expiredAt >= 0 || VeinRules.get(world) != rules || origin.distSqr(player.blockPosition()) > 64
                    || world.getGameTime() - started >= 2400;
        }

        // Drop all bindable targets immediately. Only a screen still displaying this key
        // can ask for a new survey. Never reopen a closed screen from a server tick.
        void invalidate(ServerPlayer player, String reason) {
            if (expiredAt >= 0 && RESCAN.equals(reason)) return;
            expiredAt = world.getGameTime();
            survey = null;
            cells.clear();
            traces.clear();
            sentCells = sentTraces = 0;
            complete = false;
            if (!player.isRemoved() && player.connection.hasChannel(Result.TYPE)) {
                PacketDistributor.sendToPlayer(player, result(false, reason));
            }
        }

        Result result(boolean open, String notice) {
            var page = new Result(key, world.dimension().location(), source, origin, size, width, multiple, !zone.allowRemote() || VeinSources.core(source, zone), basic,
                    List.copyOf(cells.subList(sentCells, cells.size())), List.copyOf(traces.subList(sentTraces, traces.size())),
                    complete, open, notice);
            if (source.equals(VeinSources.IE)) {
                sentCells = cells.size();
                sentTraces = traces.size();
            }
            return page;
        }

        void scan(ServerPlayer player) {
            String notice = "";
            if (source.equals(VeinSources.IE)) {
                try {
                    if (survey == null) survey = new ImmersiveSurvey(world, origin, size, width);
                    complete = survey.step(player, cells, traces);
                    if (!complete && traces.size() - sentTraces < 3072 && cells.size() - sentCells < 64) return;
                } catch (RuntimeException | LinkageError ex) {
                    VeinSources.report(source, ex);
                    cells.clear();
                    traces.clear();
                    sentCells = sentTraces = 0;
                    complete = true;
                    notice = "scan_unavailable";
                }
            } else {
                for (int i = 0; i < size; i++) cells.add(read(player, cells.size()));
                complete = cells.size() == size * size;
            }
            if (player.connection.hasChannel(Result.TYPE)) PacketDistributor.sendToPlayer(player, result(false, notice));
        }

        boolean unchanged(ServerPlayer player, int index, Cell cell) {
            if (survey == null) return sameSite(cell, read(player, index));
            try {
                return survey.matches(player, traces.get(index), cell);
            } catch (RuntimeException | LinkageError ex) {
                VeinSources.report(source, ex);
                return false;
            }
        }

        Cell read(ServerPlayer player, int index) {
            int dx = index % size - size / 2, dz = index / size - size / 2;
            int x = (Math.floorDiv(origin.getX(), width) + dx) * width + width / 2;
            int z = (Math.floorDiv(origin.getZ(), width) + dz) * width + width / 2;
            var center = new BlockPos(x, origin.getY(), z);
            var point = dx == 0 && dz == 0 ? origin : center;
            var empty = new Cell(center, null, "", 0, 0, List.of(), List.of());
            if (!VirtualMining.allowed(world, point, player.getUUID(), false)) return empty;
            if (source.equals(VeinSources.MKE)) {
                var reserve = VeinLedger.get(world).region(world, point, rules, zone, false);
                if (reserve == null) return empty;
                var id = reserve.layer(basic || reserve.layer(false) == null);
                if (id == null) return empty;
                var vein = rules.existing(zone, id);
                if (vein == null) return empty;
                var profile = reserve.deposit(rules, vein, false);
                var rows = new ArrayList<Output>();
                for (var product : profile.products()) {
                    var range = profile.range(product, false);
                    rows.add(new Output(product.normal().id(), range.min(), range.max(), product == profile.associate(), product.sample()));
                }
                long balance = vein.base() ? -1 : reserve.previewBalance(world.getServer().overworld().getGameTime(), zone);
                return new Cell(point, id, vein.name(), profile.grade(), balance, rows, List.of());
            }
            try {
                var pos = VeinSources.locate(world, point, source, zone);
                if (pos == null || !VeinSources.validColumn(world, point, pos, source, zone)
                        || !point.equals(pos) && !VirtualMining.allowed(world, pos, player.getUUID(), false)) return empty;
                var site = VeinSources.lookup(source, world, pos);
                if (site == null || !VeinSources.allowedDrops(site)) return empty;
                var ores = site.ores().stream().limit(27).map(stack -> new Output(net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(stack.getItem()), stack.getCount(), stack.getCount(), false, false)).toList();
                return new Cell(pos, site.mineralId(), site.mineralId().getPath(), 0, site.remaining(), ores, List.of());
            } catch (RuntimeException | LinkageError e) {
                VeinSources.report(source, e);
                return empty;
            }
        }
    }

    static void open(ServerPlayer player, InteractionHand hand) {
        open(player, hand, false);
    }

    private static void open(ServerPlayer player, InteractionHand hand, boolean basic) {
        if (player.isSpectator() || !player.getItemInHand(hand).is(EnthalpyItems.VEIN_PROSPECTOR.get())) return;
        var options = ProspectorItem.sources(player.serverLevel());
        if (options.isEmpty()) {
            player.displayClientMessage(VirtualMining.text("disabled"), true);
            return;
        }
        var source = VeinResonatorItem.preferred(player.getItemInHand(hand));
        if (source == null || !options.contains(source)) source = options.getFirst();
        var session = new Session(player, hand, source, options.size() > 1, basic);
        ACTIVE.put(player, session);
        player.getCooldowns().addCooldown(EnthalpyItems.VEIN_PROSPECTOR.get(), 10);
        if (player.connection.hasChannel(Result.TYPE)) PacketDistributor.sendToPlayer(player, session.result(true, ""));
    }

    private static void step(ServerTickEvent.Post event) {
        if (ACTIVE.isEmpty()) return;
        ACTIVE.entrySet().removeIf(entry -> {
            var session = entry.getValue();
            var player = entry.getKey();
            if (player == null) return true;
            if (!session.holding(player)) {
                session.invalidate(player, ENDED);
                return true;
            }
            if (session.stale(player)) {
                session.invalidate(player, RESCAN);
                return session.world.getGameTime() - session.expiredAt >= 600;
            }
            if (!session.complete) session.scan(player);
            return false;
        });
    }

    private static boolean sameSite(Cell previous, Cell now) {
        return now.present() && previous.point.equals(now.point) && previous.deposit.equals(now.deposit)
                && previous.grade == now.grade && previous.products.equals(now.products)
                && previous.shares.stream().map(MineralShare::id).toList().equals(now.shares.stream().map(MineralShare::id).toList());
    }

    static void handle(ServerPlayer player, Request request) {
        var session = ACTIVE.get(player);
        if (session == null || session.key != request.key) return;
        if (request.action == CLOSE || !session.holding(player)) {
            ACTIVE.remove(player);
            if (request.action != CLOSE) session.invalidate(player, ENDED);
            return;
        }
        boolean stale = session.stale(player);
        boolean layer = request.action == LAYER && VeinSources.MKE.equals(session.source);
        if (stale && request.action != REFRESH && request.action != NEXT && !layer) {
            session.invalidate(player, RESCAN);
            return;
        }
        long time = session.world.getGameTime();
        if (!stale && time < session.lastRequest + 3) return;
        var choices = ProspectorItem.sources(session.world);
        if (choices.isEmpty()) {
            ACTIVE.remove(player);
            session.invalidate(player, ENDED);
            return;
        }
        if (request.action == NEXT || request.action == REFRESH || layer) {
            if (!stale && time < session.started + 8) return;
            if (request.action == NEXT) ProspectorItem.select(player, player.getItemInHand(session.hand), VeinSources.next(choices, session.source));
            open(player, session.hand, layer ? !session.basic : session.basic);
            return;
        }
        if (!choices.contains(session.source)) {
            session.invalidate(player, RESCAN);
            return;
        }
        session.lastRequest = time;
        int index = request.action;
        boolean projected = session.source.equals(VeinSources.IE);
        if (index < 0 || projected && !session.complete || index >= (projected ? session.traces.size() : session.cells.size())) return;
        var cell = projected ? session.traces.get(index).resolve(session.cells) : session.cells.get(index);
        var other = session.hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        var card = player.getItemInHand(other);
        String notice;
        if (!cell.present() || !session.zone.allowRemote() || VeinSources.core(session.source, session.zone)) notice = "scan_restricted";
        else if (!(card.getItem() instanceof VeinResonatorItem item) || !item.remote()) notice = "scan_remote_only";
        else if (!session.unchanged(player, index, cell)) notice = "scan_changed";
        else {
            notice = item.recordFromMap(player, other, cell.point(), session.source) ? "scan_bound"
                    : VeinResonatorItem.awaitingConfirmation(player, card, session.source, cell.point()) ? "scan_confirm" : "scan_restricted";
        }
        if (player.connection.hasChannel(Result.TYPE)) PacketDistributor.sendToPlayer(player, session.result(false, notice));
    }
}
