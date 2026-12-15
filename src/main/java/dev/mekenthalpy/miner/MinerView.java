package dev.mekenthalpy.miner;

import io.netty.buffer.Unpooled;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Menu-only snapshot. It carries no authority and never contains a binding token. */
public record MinerView(boolean enabled, boolean virtual, boolean running, boolean remote, boolean external, boolean basic,
                        String status, String name, String label, String target, long balance, long paid, long energy,
                        long perTick, int ticks, int selected, int silkMultiplier, boolean silkAvailable,
                        boolean silkApplied, boolean pendingSilk, List<Entry> entries, Effects effects, Source source) {
    public record Source(ResourceLocation id, boolean switchable, boolean needsCore, boolean regional,
                         boolean bound, long horizontalSquared, List<MineralShare> minerals, int grade) {
        Source(ResourceLocation id, boolean switchable, boolean needsCore, boolean regional, boolean bound) {
            this(id, switchable, needsCore, regional, bound, -1, List.of(), 0);
        }

        Source withDistance(long squared) {
            return new Source(id, switchable, needsCore, regional, bound, squared, minerals, grade);
        }

        Source withMinerals(List<MineralShare> entries) {
            return new Source(id, switchable, needsCore, regional, bound, horizontalSquared, entries, grade);
        }

        Source withGrade(int value) {
            return new Source(id, switchable, needsCore, regional, bound, horizontalSquared, minerals, value);
        }

        public static final Source DEFAULT = new Source(VeinSources.MKE, false, false, false, false);

        public Component title() {
            return VeinSources.title(id);
        }

        static Source read(FriendlyByteBuf buffer, boolean external) {
            if (!buffer.isReadable()) return external ? new Source(VeinSources.IE, false, true, false, false) : DEFAULT;
            return new Source(buffer.readResourceLocation(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                    buffer.readVarLong() - 1, buffer.readList(b -> new MineralShare(b.readResourceLocation(), b.readVarInt(), b.readVarLong())), buffer.isReadable() ? buffer.readVarInt() : 0);
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeResourceLocation(id);
            buffer.writeBoolean(switchable);
            buffer.writeBoolean(needsCore);
            buffer.writeBoolean(regional);
            buffer.writeBoolean(bound);
            buffer.writeVarLong(horizontalSquared + 1);
            buffer.writeCollection(minerals, (b, share) -> {
                b.writeResourceLocation(share.id());
                b.writeVarInt(share.weight());
                b.writeVarLong(share.remaining());
            });
            buffer.writeVarInt(grade);
        }
    }

    public boolean outsideRange() {
        return "local_distance".equals(status) || "local_dimension".equals(status);
    }

    public Component rangeDetails() {
        if (source.horizontalSquared() < 0) return VirtualMining.text("local_dimension");
        String distance = BigDecimal.valueOf(Math.sqrt(source.horizontalSquared())).setScale(2, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
        return VirtualMining.text("horizontal_distance", distance, VeinResonatorItem.LOCAL_RADIUS);
    }

    public boolean ie() {
        return source.id().equals(VeinSources.IE);
    }

    /** Preserve the fields of the earlier miner screen packet before the optional effect and source fields. */
    public record Effects(int batches, int conservation, int credit, int fortune, double silkCost, double remoteCost) {
        public static final Effects NONE = new Effects(1, 0, 0, 0, 1, 1);

        static Effects read(FriendlyByteBuf buffer) {
            if (!buffer.isReadable()) return NONE;
            return new Effects(buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readDouble(), buffer.readDouble());
        }

        void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(batches);
            buffer.writeVarInt(conservation);
            buffer.writeVarInt(credit);
            buffer.writeVarInt(fortune);
            buffer.writeDouble(silkCost);
            buffer.writeDouble(remoteCost);
        }
    }

    public double effectiveSilk() {
        return Math.max(1, silkMultiplier * effects.silkCost);
    }

    public record Entry(ResourceLocation item, int count, ResourceLocation sample, boolean included, int maximum, boolean associate) {
        public Entry(ResourceLocation item, int count, ResourceLocation sample, boolean included) {
            this(item, count, sample, included, count, false);
        }

        public boolean locked() {
            return sample != null;
        }

        public Component display() {
            var result = VirtualMining.text("entry", BuiltInRegistries.ITEM.get(item).getDescription(),
                    count == maximum ? Integer.toString(count) : count + "–" + maximum);
            if (associate) result = VirtualMining.text("companion", result);
            if (locked()) return VirtualMining.text("requires", result, BuiltInRegistries.ITEM.get(sample).getDescription());
            return included ? result : result.withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
        }
    }

    public static final MinerView EMPTY = new MinerView(false, false, false, false, false, false, "idle",
            "", "", "", 0, 0, 0, 0, 0, 0, 1, false, false, false, List.of(), Effects.NONE, Source.DEFAULT);

    public Component deposit() {
        if (source.minerals().size() > 1) return MineralShare.summary(source.minerals());
        if (name.isEmpty()) return VirtualMining.text("no_site");
        ResourceLocation id = ResourceLocation.parse(name);
        return VeinSources.deposit(source.id(), id, label);
    }

    public Component stock() {
        if (name.isEmpty()) return VirtualMining.text(remote ? "remote" : "local");
        return external ? balance < 0 ? VirtualMining.text("infinite") : VirtualMining.text("remaining", balance)
                : basic ? VirtualMining.text("base") : balance == 0 && !name.isEmpty() ? VirtualMining.text("normal_only") : VirtualMining.text("rich", balance);
    }

    byte[] pack() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeBoolean(enabled);
            buffer.writeBoolean(virtual);
            buffer.writeBoolean(running);
            buffer.writeBoolean(remote);
            buffer.writeBoolean(external);
            buffer.writeBoolean(basic);
            buffer.writeUtf(status);
            buffer.writeUtf(name);
            buffer.writeUtf(label);
            buffer.writeUtf(target);
            buffer.writeVarLong(balance);
            buffer.writeVarLong(paid);
            buffer.writeVarLong(energy);
            buffer.writeVarLong(perTick);
            buffer.writeVarInt(ticks);
            buffer.writeVarInt(selected);
            buffer.writeVarInt(silkMultiplier);
            buffer.writeBoolean(silkAvailable);
            buffer.writeBoolean(silkApplied);
            buffer.writeBoolean(pendingSilk);
            buffer.writeVarInt(entries.size());
            for (var row : entries) {
                buffer.writeResourceLocation(row.item);
                buffer.writeVarInt(row.count);
                buffer.writeNullable(row.sample, FriendlyByteBuf::writeResourceLocation);
                buffer.writeBoolean(row.included);
                buffer.writeVarInt(row.maximum);
                buffer.writeBoolean(row.associate);
            }
            effects.write(buffer);
            source.write(buffer);
            byte[] data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);
            return data;
        } finally {
            buffer.release();
        }
    }

    static MinerView unpack(byte[] values) {
        if (values.length == 0) return EMPTY;
        var buffer = new FriendlyByteBuf(Unpooled.wrappedBuffer(values));
        try {
            boolean enabled = buffer.readBoolean(), virtual = buffer.readBoolean(), running = buffer.readBoolean();
            boolean remote = buffer.readBoolean(), external = buffer.readBoolean();
            return new MinerView(enabled, virtual, running, remote, external, buffer.readBoolean(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
                    buffer.readUtf(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                    buffer.readBoolean(), buffer.readBoolean(), entries(buffer), Effects.read(buffer), Source.read(buffer, external));
        } finally {
            buffer.release();
        }
    }

    private static List<Entry> entries(FriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > 27) throw new IllegalArgumentException("Invalid mineral output count");
        var list = new ArrayList<Entry>(size);
        for (int i = 0; i < size; i++) {
            list.add(new Entry(buffer.readResourceLocation(), buffer.readVarInt(),
                    buffer.readNullable(FriendlyByteBuf::readResourceLocation), buffer.readBoolean(), buffer.readVarInt(), buffer.readBoolean()));
        }
        return List.copyOf(list);
    }
}
