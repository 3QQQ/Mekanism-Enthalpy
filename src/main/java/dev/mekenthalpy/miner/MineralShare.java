package dev.mekenthalpy.miner;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** The actual integer weights of one IE column, grouped by mineral for display only. */
public record MineralShare(ResourceLocation id, int weight, long remaining) {
    public static Component summary(List<MineralShare> entries) {
        var title = Component.empty().append(VirtualMining.mineralName(entries.getFirst().id()));
        if (entries.size() >= 2) title.append(" + ").append(VirtualMining.mineralName(entries.get(1).id()));
        if (entries.size() > 2) title.append(" +" + (entries.size() - 2));
        return title;
    }

    public static void describe(List<Component> lines, List<MineralShare> entries, boolean showStock) {
        int total = entries.stream().mapToInt(MineralShare::weight).sum();
        for (var row : entries) {
            var chance = BigDecimal.valueOf(row.weight() * 100L).divide(BigDecimal.valueOf(Math.max(1, total)),
                    1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
            var name = Component.empty().append(VirtualMining.mineralName(row.id())).append(" · " + chance + "%");
            if (showStock) {
                name.append(" · ").append(row.remaining() < 0 ? VirtualMining.text("infinite")
                        : row.remaining() == 0 ? VirtualMining.text("exhausted") : VirtualMining.text("remaining", row.remaining()));
                if (row.remaining() == 0) name.withStyle(ChatFormatting.DARK_GRAY);
            }
            lines.add(name);
        }
    }

    // Do not put a stale balance on the binding card. Only the open machine has current balances.
    static void save(CompoundTag data, List<MineralShare> entries) {
        var list = new ListTag();
        for (var row : entries) {
            var tag = new CompoundTag();
            tag.putString("id", row.id().toString());
            tag.putInt("weight", row.weight());
            list.add(tag);
        }
        data.put("minerals", list);
    }

    static List<MineralShare> read(CompoundTag data) {
        var rows = new ArrayList<MineralShare>();
        for (var value : data.getList("minerals", Tag.TAG_COMPOUND)) {
            var tag = (CompoundTag) value;
            var id = ResourceLocation.tryParse(tag.getString("id"));
            if (id != null) rows.add(new MineralShare(id, Math.clamp(tag.getInt("weight"), 0, 1_000), -1));
        }
        return List.copyOf(rows);
    }
}
