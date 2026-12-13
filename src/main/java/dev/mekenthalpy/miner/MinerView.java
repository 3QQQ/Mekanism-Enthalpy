package dev.mekenthalpy.miner;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Menu-only snapshot. It carries no authority and never contains a binding token. */
public record MinerView(boolean enabled, boolean virtual, boolean running, boolean remote, boolean ie, boolean basic,
                        String status, String name, String label, String target, long balance, long paid, long energy,
                        long perTick, int ticks, int selected, int silkMultiplier, boolean silkAvailable,
                        boolean silkApplied, boolean pendingSilk, List<Entry> entries, Effects effects) {
    /** Extra fields trail the RC.3 payload, so its existing reader can still read the common part. */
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

    public record Entry(ResourceLocation item, int count, ResourceLocation sample, boolean included) {
        public boolean locked() {
            return sample != null;
        }

        public Component display() {
            var result = VirtualMining.text("entry", BuiltInRegistries.ITEM.get(item).getDescription(), count);
            if (locked()) return VirtualMining.text("requires", result, BuiltInRegistries.ITEM.get(sample).getDescription());
            return included ? result : result.withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
        }
    }

    public static final MinerView EMPTY = new MinerView(false, false, false, false, false, false, "idle",
            "", "", "", 0, 0, 0, 0, 0, 0, 1, false, false, false, List.of(), Effects.NONE);

    public Component deposit() {
        if (name.isEmpty()) return VirtualMining.text("no_site");
        ResourceLocation id = ResourceLocation.parse(name);
        return ie ? VirtualMining.mineralName(id) : VeinRules.display(id, label);
    }

    public Component stock() {
        return ie ? balance < 0 ? VirtualMining.text("infinite") : VirtualMining.text("remaining", balance)
                : basic ? VirtualMining.text("base") : balance == 0 && !name.isEmpty() ? VirtualMining.text("normal_only") : VirtualMining.text("rich", balance);
    }

    byte[] pack() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeBoolean(enabled);
            buffer.writeBoolean(virtual);
            buffer.writeBoolean(running);
            buffer.writeBoolean(remote);
            buffer.writeBoolean(ie);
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
            }
            effects.write(buffer);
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
            return new MinerView(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
                    buffer.readBoolean(), buffer.readBoolean(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(),
                    buffer.readUtf(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(),
                    buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean(),
                    buffer.readBoolean(), buffer.readBoolean(), entries(buffer), Effects.read(buffer));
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
                    buffer.readNullable(FriendlyByteBuf::readResourceLocation), buffer.readBoolean()));
        }
        return List.copyOf(list);
    }
}
