package dev.mekenthalpy.miner;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** One ledger per save, even when the machine and the sampled region are in different dimensions. */
public final class VeinLedger extends SavedData {
    private final Map<ResourceLocation, Integer> widths = new HashMap<>();
    private static final Factory<VeinLedger> FACTORY = new Factory<>(VeinLedger::new, VeinLedger::read);
    private final Map<Region, Reserve> regions = new HashMap<>();
    private final Map<UUID, Binding> bindings = new HashMap<>();
    private long salt = UUID.randomUUID().getLeastSignificantBits();

    public static VeinLedger get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "mekenthalpy_veins");
    }

    public record Region(ResourceLocation dimension, int x, int z) {
        public static Region at(ServerLevel level, BlockPos pos) {
            int width = get(level).width(VeinRules.get(level).zone(level));
            return new Region(level.dimension().location(), Math.floorDiv(pos.getX(), width), Math.floorDiv(pos.getZ(), width));
        }
    }

    // Never repartition an already surveyed dimension on reload. This prevents a second balance for the same site.
    int width(VeinRules.Zone zone) {
        return widths.getOrDefault(zone.dimension(), 16 * zone.regionChunks());
    }

    void rememberWidth(VeinRules.Zone zone) {
        if (widths.putIfAbsent(zone.dimension(), width(zone)) == null) setDirty();
    }

    public record Binding(UUID owner, ResourceLocation dimension, BlockPos pos, BlockPos extraction, ResourceLocation provider,
                          String fingerprint, boolean verifiedCore, boolean remote) {}

    public UUID bind(Binding binding) {
        UUID token = UUID.randomUUID();
        bindings.put(token, binding);
        setDirty();
        return token;
    }

    public Binding lookup(UUID token) {
        return token == null ? null : bindings.get(token);
    }

    public void forget(UUID token, UUID owner) {
        var binding = lookup(token);
        if (binding != null && binding.owner.equals(owner)) {
            bindings.remove(token);
            setDirty();
        }
    }

    public final class Reserve {
        private final ResourceLocation base;
        private final ResourceLocation special;
        private final long yieldSeed;
        private VeinVariation.Survey survey;
        private long sequence;
        private int remaining;
        private int recordedLimit;
        private int conservationCredit;
        private long last;

        private Reserve(Region key, ResourceLocation base, ResourceLocation special, int remaining, int recordedLimit, long last) {
            this.yieldSeed = salt ^ (key.x * 0x632BE59BD9B4E019L) ^ (key.z * 0x9E3779B97F4A7C15L)
                    ^ ((long) key.dimension.hashCode() << 32) ^ java.util.Objects.hashCode(special);
            this.base = base;
            this.special = special;
            this.remaining = remaining;
            this.recordedLimit = recordedLimit;
            this.last = last;
        }

        public ResourceLocation layer(boolean basic) {
            return basic ? base : special;
        }

        public VeinVariation.Deposit deposit(VeinRules rules, VeinRules.Vein vein, boolean commit) {
            var profile = rules.profile(vein);
            var products = rules.products(vein);
            if (profile == null || !vein.id().equals(special)) return VeinVariation.Deposit.fixed(products);
            var candidates = rules.associates(vein);
            var chosen = survey == null ? profile.choose(yieldSeed, candidates) : survey;
            if (commit && survey == null) {
                survey = chosen;
                setDirty();
            }
            VeinRules.Product associate = null;
            for (var option : candidates) {
                if (option.normal().id().equals(chosen.associate())) {
                    associate = option;
                    var all = new java.util.ArrayList<>(products);
                    all.add(option);
                    products = java.util.List.copyOf(all);
                    break;
                }
            }
            return new VeinVariation.Deposit(chosen.grade(), profile.spread(), products, associate);
        }

        // A preview cannot advance or reroll the sequence. Index by original output, even through filters.
        int amount(VeinVariation.Range range, int output, int batch) {
            if (range.min() == range.max()) return range.min();
            long value = yieldSeed + (sequence + batch) * 0x9E3779B97F4A7C15L + output * 0xD1B54A32D192ED03L;
            value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
            value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
            return range.min() + Math.floorMod(value ^ (value >>> 31), range.max() - range.min() + 1);
        }

        void delivered(int batches) {
            sequence += batches;
            setDirty();
        }

        /** Forecast for a scanner. Do not touch the actual reserve, recharge clock or saved width. */
        public int previewBalance(long now, VeinRules.Zone zone) {
            int limit = zone.richCapacity();
            int value = remaining;
            if (recordedLimit < 0 && zone.legacyRichCapacity() > 0 && value <= zone.legacyRichCapacity()
                    && limit > zone.legacyRichCapacity()) value += limit - zone.legacyRichCapacity();
            if (value >= limit) return limit;
            if (recordedLimit >= 0 && recordedLimit != limit && value >= recordedLimit) return value;
            return value + (int) Math.min(limit - value, Math.max(0L, now - last) / zone.rechargeTicks());
        }

        public int balance(long now, VeinRules.Zone zone) {
            int limit = zone.richCapacity();
            if (recordedLimit != limit) {
                // RC.2 wrote no capacity. Only rules declaring their old limit opt into the one-time increase.
                // Keep prior debits and the recharge clock. A later pack reload must never grant the difference again.
                int previous = zone.legacyRichCapacity();
                if (recordedLimit < 0 && previous > 0 && remaining <= previous && limit > previous) {
                    remaining += limit - previous;
                } else if (recordedLimit >= 0 && remaining >= recordedLimit) {
                    last = now;
                }
                if (remaining >= limit) {
                    remaining = limit;
                    last = now;
                }
                recordedLimit = limit;
                setDirty();
            }
            if (remaining < limit && now > last) {
                long credit = (now - last) / zone.rechargeTicks();
                if (credit > 0) {
                    remaining += (int) Math.min(limit - remaining, credit);
                    last = remaining == limit ? now : last + credit * zone.rechargeTicks();
                    setDirty();
                }
            }
            return remaining;
        }

        public boolean spend(long now, VeinRules.Zone zone) {
            return spend(now, zone, 1, 0);
        }

        int conservationCredit() {
            return conservationCredit;
        }

        /** Debit all rich batches before applying the rebate. A rebate cannot fund its own operation. */
        boolean spend(long now, VeinRules.Zone zone, int count, int percent) {
            if (count <= 0 || percent < 0 || percent >= 100 || balance(now, zone) < count) return false;
            if (remaining == zone.richCapacity()) last = now;
            int credit = conservationCredit + count * percent;
            remaining = remaining - count + credit / 100;
            conservationCredit = credit % 100;
            setDirty();
            return true;
        }
    }

    /** Surveying never overwrites an assigned layer, even if a pack removes its definition. */
    public Reserve region(ServerLevel level, BlockPos target, VeinRules rules, VeinRules.Zone zone, boolean commit) {
        var key = Region.at(level, target);
        var found = regions.get(key);
        if (found != null) return found;
        var base = rules.choose(zone, level, key.x, key.z, salt, true);
        var special = rules.choose(zone, level, key.x, key.z, salt, false);
        if (base == null && special == null) return null;
        var reserve = new Reserve(key, base == null ? null : base.id(), special == null ? null : special.id(),
                zone.richCapacity(), zone.richCapacity(), level.getServer().overworld().getGameTime());
        if (commit) {
            rememberWidth(zone);
            regions.put(key, reserve);
            setDirty();
        }
        return reserve;
    }

    @Override
    public CompoundTag save(CompoundTag data, HolderLookup.Provider registries) {
        data.putLong("salt", salt);
        var sizes = new CompoundTag();
        widths.forEach((dimension, width) -> sizes.putInt(dimension.toString(), width));
        data.put("widths", sizes);
        var list = new ListTag();
        regions.forEach((key, reserve) -> {
            var entry = new CompoundTag();
            entry.putString("dimension", key.dimension.toString());
            entry.putInt("x", key.x);
            entry.putInt("z", key.z);
            if (reserve.base != null) entry.putString("base", reserve.base.toString());
            if (reserve.special != null) entry.putString("special", reserve.special.toString());
            entry.putInt("remaining", reserve.remaining);
            if (reserve.survey != null) {
                entry.putInt("grade", reserve.survey.grade());
                if (reserve.survey.associate() != null) entry.putString("associate", reserve.survey.associate().toString());
                entry.putLong("batch_sequence", reserve.sequence);
            }
            if (reserve.conservationCredit != 0) entry.putInt("conservation_credit", reserve.conservationCredit);
            if (reserve.recordedLimit >= 0) entry.putInt("limit", reserve.recordedLimit);
            entry.putLong("last", reserve.last);
            list.add(entry);
        });
        data.put("regions", list);
        var tokens = new ListTag();
        bindings.forEach((id, binding) -> {
            var entry = new CompoundTag();
            entry.putUUID("token", id);
            entry.putUUID("owner", binding.owner);
            entry.putString("dimension", binding.dimension.toString());
            entry.putLong("pos", binding.pos.asLong());
            if (!binding.pos.equals(binding.extraction)) entry.putLong("extraction", binding.extraction.asLong());
            entry.putString("provider", VeinSources.key(binding.provider));
            entry.putString("fingerprint", binding.fingerprint);
            entry.putBoolean("verified_core", binding.verifiedCore);
            // Before local bindings were supported all saved credentials were remote.
            if (!binding.remote) entry.putBoolean("local", true);
            tokens.add(entry);
        });
        data.put("bindings", tokens);
        return data;
    }

    private static VeinLedger read(CompoundTag data, HolderLookup.Provider registries) {
        VeinLedger ledger = new VeinLedger();
        ledger.salt = data.getLong("salt");
        var sizes = data.getCompound("widths");
        for (String key : sizes.getAllKeys()) {
            int width = sizes.getInt(key);
            if (width >= 16 && width <= 2048 && width % 16 == 0) ledger.widths.put(ResourceLocation.parse(key), width);
        }
        for (Tag value : data.getList("regions", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) value;
            var region = new Region(ResourceLocation.parse(row.getString("dimension")), row.getInt("x"), row.getInt("z"));
            var reserve = ledger.new Reserve(region, row.contains("base") ? ResourceLocation.tryParse(row.getString("base")) : null,
                    row.contains("special") ? ResourceLocation.tryParse(row.getString("special")) : null,
                    Math.max(0, row.getInt("remaining")), row.contains("limit", Tag.TAG_INT) ? row.getInt("limit") : -1,
                    row.getLong("last"));
            if (row.getInt("grade") > 0) {
                reserve.survey = new VeinVariation.Survey(Math.min(1000, row.getInt("grade")),
                        row.contains("associate") ? ResourceLocation.tryParse(row.getString("associate")) : null);
                reserve.sequence = row.getLong("batch_sequence");
            }
            reserve.conservationCredit = Math.clamp(row.getInt("conservation_credit"), 0, 99);
            ledger.regions.put(region, reserve);
        }
        for (Tag value : data.getList("bindings", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) value;
            var pos = BlockPos.of(row.getLong("pos"));
            var extraction = row.contains("extraction") ? BlockPos.of(row.getLong("extraction")) : pos;
            ledger.bindings.put(row.getUUID("token"), new Binding(row.getUUID("owner"), ResourceLocation.parse(row.getString("dimension")),
                    pos, extraction, VeinSources.id(row.getString("provider")), row.getString("fingerprint"), row.getBoolean("verified_core"), !row.getBoolean("local")));
        }
        return ledger;
    }
}
