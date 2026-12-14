package dev.mekenthalpy.upgrade;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.config.UpgradeServerConfig;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.miner.MinerView;
import java.util.Optional;
import mekanism.common.config.MekanismConfig;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;

/** Values for a single Digital Miner, resolved through the same socket and permission rules as its menu. */
public final class MinerUpgrades {
    record Fortune(int level, double energyMultiplier) {
        int effectiveLevel(ServerLevel level) {
            return level.holder(Enchantments.FORTUNE).map(holder -> Math.min(this.level, holder.value().getMaxLevel())).orElse(0);
        }

        static final Codec<Fortune> CODEC = RecordCodecBuilder.create(b -> b.group(
                UpgradeRules.wholeNumber(1, 255).fieldOf("level").forGetter(Fortune::level),
                Codec.doubleRange(1, 64).fieldOf("energy_multiplier").forGetter(Fortune::energyMultiplier)
        ).apply(b, Fortune::new));
    }

    record Options(Optional<Fortune> fortune, Optional<Double> silkCost, Optional<Double> remoteSurcharge,
                   Optional<Integer> batches, Optional<Integer> conservationPercent) {
        static final MapCodec<Options> CODEC = RecordCodecBuilder.mapCodec(b -> b.group(
                Fortune.CODEC.optionalFieldOf("mining_fortune").forGetter(Options::fortune),
                Codec.doubleRange(0, 1).optionalFieldOf("silk_energy_multiplier").forGetter(Options::silkCost),
                Codec.doubleRange(0, 1).optionalFieldOf("remote_surcharge_multiplier").forGetter(Options::remoteSurcharge),
                UpgradeRules.wholeNumber(2, 16).optionalFieldOf("parallel_batches").forGetter(Options::batches),
                UpgradeRules.wholeNumber(1, 99).optionalFieldOf("conservation_percent").forGetter(Options::conservationPercent)
        ).apply(b, Options::new));

        // Existing packs define the first copy's total. Further sockets each add one batch.
        int applyParallel(int current) {
            if (batches.isEmpty()) return current;
            return current == 1 ? batches.get() : current + 1;
        }

        // Round only the combined rate. The shared reserve still carries percentages in whole points.
        int rebate(int copies) {
            if (copies == 0) return 0;
            double remaining = 1 - conservationPercent.orElseThrow() / 100D;
            return (int) Math.min(99, Math.round((1 - Math.pow(remaining, copies)) * 100));
        }

        int copyLimit(int configured, int slots, int batchLimit) {
            if (!present()) return configured;
            boolean needsResonator = batches.isPresent() || remoteSurcharge.isPresent() || conservationPercent.isPresent();
            int limit = Math.min(configured, Math.max(0, slots - (needsResonator ? 1 : 0)));
            if (batches.isPresent()) {
                int useful = batchLimit < 2 ? 0 : 1 + Math.max(0, batchLimit - batches.get());
                return Math.min(limit, useful);
            }
            if (conservationPercent.isPresent()) {
                while (limit > 1 && rebate(limit - 1) == 99) limit--;
            }
            var factor = silkCost.isPresent() ? silkCost : remoteSurcharge;
            if (factor.isPresent() && (factor.get() == 0 || factor.get() == 1)) return Math.min(limit, 1);
            return limit;
        }

        boolean present() {
            return fortune.isPresent() || silkCost.isPresent() || remoteSurcharge.isPresent()
                    || batches.isPresent() || conservationPercent.isPresent();
        }

        boolean matches(UpgradeRules.Specialization effect) {
            return fortune.isPresent() == (effect == UpgradeRules.Specialization.MINING_FORTUNE)
                    && silkCost.isPresent() == (effect == UpgradeRules.Specialization.SILK_EFFICIENCY)
                    && remoteSurcharge.isPresent() == (effect == UpgradeRules.Specialization.REMOTE_EFFICIENCY)
                    && batches.isPresent() == (effect == UpgradeRules.Specialization.PARALLEL_MINING)
                    && conservationPercent.isPresent() == (effect == UpgradeRules.Specialization.VEIN_CONSERVATION);
        }
    }

    public record Profile(int fortune, double fortuneEnergy, double silkCost, double remoteSurcharge,
                          int batches, int conservationPercent, MachineUpgrades.BulkEjection ejection) {
        public static final Profile NONE = new Profile(0, 1, 1, 1, 1, 0, null);

        public long physicalEnergy(long nativeCost, boolean silk) {
            if (nativeCost <= 0) return nativeCost;
            if (silk) {
                if (silkCost >= 1) return nativeCost;
                int multiplier = MekanismConfig.general.minerSilkMultiplier.get();
                // MEK has already applied range, height, upgrades and Silk Touch.
                return Math.max(Math.ceilDiv(nativeCost, multiplier), (long) Math.ceil(nativeCost * silkCost));
            }
            return fortune > 0 ? (long) Math.ceil(nativeCost * fortuneEnergy) : nativeCost;
        }
    }

    /** Only the modifiers that affected the quoted job are pinned. An old save has standard terms. */
    public record Terms(int batches, int conservation, double silkCost, double remoteSurcharge) {
        public static final Terms STANDARD = new Terms(1, 0, 1, 1);

        public static Terms of(Profile profile, boolean nativeDeposit, boolean eligibleForBonus, boolean silk, boolean surcharge) {
            return new Terms(nativeDeposit ? profile.batches : 1, eligibleForBonus ? profile.conservationPercent : 0,
                    silk ? profile.silkCost : 1, surcharge ? profile.remoteSurcharge : 1);
        }

        public boolean available(Terms current, int silkMultiplier) {
            return batches >= 1 && batches <= current.batches && conservation >= 0 && conservation <= current.conservation
                    && silkCost >= 0 && silkCost <= 1
                    && Math.max(1, silkMultiplier * silkCost) >= Math.max(1, silkMultiplier * current.silkCost)
                    && remoteSurcharge >= current.remoteSurcharge && remoteSurcharge <= 1;
        }

        public Terms withBatches(int count) {
            return new Terms(count, conservation, silkCost, remoteSurcharge);
        }

        public double remoteMultiplier(double base) {
            return base > 1 && remoteSurcharge < 1 ? 1 + (base - 1) * remoteSurcharge : base;
        }

        public CompoundTag save() {
            var tag = new CompoundTag();
            tag.putInt("batches", batches);
            tag.putInt("conservation", conservation);
            tag.putDouble("silk_cost", silkCost);
            tag.putDouble("surcharge", remoteSurcharge);
            return tag;
        }

        public static Terms read(CompoundTag tag) {
            return tag.isEmpty() ? STANDARD : new Terms(tag.getInt("batches"), tag.getInt("conservation"),
                    tag.getDouble("silk_cost"), tag.getDouble("surcharge"));
        }
    }

    private final TileEntityDigitalMiner tile;
    private UpgradeRules lastRules;
    private InstalledUpgrades lastParts;
    private UpgradeServerConfig.Limits lastLimits;
    private BlockState lastState;
    private Profile profile = Profile.NONE;

    public MinerUpgrades(TileEntityDigitalMiner tile) {
        this.tile = tile;
    }

    public Profile current() {
        if (!(tile.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread() || tile.isRemoved()) return Profile.NONE;
        var parts = MachineUpgrades.state(tile);
        if (parts.component().isEmpty() || parts.augments().isEmpty()) return Profile.NONE;
        var rules = UpgradeRules.current(level);
        var limits = UpgradeServerConfig.limits();
        var state = tile.getBlockState();
        if (lastParts != parts || lastRules != rules || lastLimits != limits || lastState != state) {
            profile = resolve(level, parts, rules, limits);
            lastParts = parts;
            lastRules = rules;
            lastLimits = limits;
            lastState = state;
        }
        return profile;
    }

    static int maxSlots(UpgradeRules rules, UpgradeRules.Augment augment) {
        return rules.components().entrySet().stream()
                .filter(entry -> rules.satisfiesComponent(entry.getKey(), augment.requiredComponent()))
                .mapToInt(entry -> entry.getValue().slots()).max().orElse(0);
    }

    /** An installed part remains removable while the selected mode puts its effect on standby. */
    public static int displayMask(TileEntityDigitalMiner tile, int mask, MinerView view) {
        var definitions = UpgradeRules.current((ServerLevel) tile.getLevel()).augments();
        int coveredBatches = 1;
        int rebateCopies = 0;
        double silkCost = 1, surcharge = 1;
        for (var socket : MachineUpgrades.state(tile).augments()) {
            int bit = 1 << socket.index();
            if ((mask & bit) == 0) continue;
            var def = definitions.get(BuiltInRegistries.ITEM.getKey(socket.stack().getItem()));
            var mining = def.installRules().mining();
            // Only show the copies needed to reach the current quote. A paid cycle can have weaker terms.
            boolean enabled;
            if (def.specialization().orElse(null) == UpgradeRules.Specialization.VEIN_RESONATOR) {
                enabled = !view.outsideRange();
            } else if (mining.batches().isPresent()) {
                enabled = view.virtual() && !view.external() && coveredBatches < view.effects().batches();
                coveredBatches = mining.applyParallel(coveredBatches);
            } else if (mining.fortune().isPresent()) {
                enabled = !view.virtual() && view.effects().fortune() > 0;
            } else if (mining.silkCost().isPresent()) {
                enabled = view.silkApplied() && view.silkMultiplier() * silkCost > view.effectiveSilk();
                silkCost *= mining.silkCost().get();
            } else if (mining.remoteSurcharge().isPresent()) {
                enabled = view.virtual() && view.remote() && view.energy() > 0 && surcharge > MinerBridge.of(tile).linkSurcharge();
                surcharge *= mining.remoteSurcharge().get();
            } else if (mining.conservationPercent().isPresent()) {
                enabled = view.virtual() && view.balance() > 0 && mining.rebate(rebateCopies) < view.effects().conservation();
                rebateCopies++;
            } else {
                enabled = def.specialization().orElse(null) != UpgradeRules.Specialization.BULK_EJECTION || tile.getDoEject();
            }
            if (!enabled) mask &= ~bit;
        }
        return mask;
    }

    private Profile resolve(ServerLevel level, InstalledUpgrades parts, UpgradeRules rules, UpgradeServerConfig.Limits limits) {
        int mask = MachineUpgrades.stats(level, tile, parts).activeAugmentMask();
        if (mask == 0) return Profile.NONE;
        int fortune = 0, batches = 1, conservation = 0, rebateCopies = 0;
        double fortuneEnergy = 1, silkCost = 1, surcharge = 1;
        MachineUpgrades.BulkEjection ejection = null;
        for (var socket : parts.augments()) {
            if ((mask & (1 << socket.index())) == 0) continue;
            var rule = rules.augments().get(BuiltInRegistries.ITEM.getKey(socket.stack().getItem())).installRules();
            var mining = rule.mining();
            if (mining.fortune().isPresent()) {
                var configured = mining.fortune().orElseThrow();
                // The first copy retains the pack's original level and cost. Extra levels are local to the loot tool.
                if (fortune == 0) {
                    fortune = configured.effectiveLevel(level);
                    fortuneEnergy = configured.energyMultiplier();
                } else if (fortune < 255) {
                    fortune++;
                    fortuneEnergy += configured.energyMultiplier() - 1;
                }
            }
            if (mining.silkCost().isPresent()) silkCost *= mining.silkCost().get();
            if (mining.remoteSurcharge().isPresent()) surcharge *= mining.remoteSurcharge().get();
            batches = mining.applyParallel(batches);
            if (mining.conservationPercent().isPresent()) conservation = mining.rebate(++rebateCopies);
            ejection = rule.bulkEjection().orElse(ejection);
        }
        return new Profile(fortune, fortuneEnergy, silkCost, surcharge,
                Math.min(batches, limits.maxProcessingOperationsPerTick()), conservation, ejection);
    }
}
