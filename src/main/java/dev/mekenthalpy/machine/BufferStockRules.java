package dev.mekenthalpy.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

record BufferStockRules(Rule left, Rule right) {
    static final int SLOTS_PER_BAY = 4;
    static final int MAX_TARGET = SLOTS_PER_BAY * Item.ABSOLUTE_MAX_STACK_SIZE;
    static final BufferStockRules EMPTY = new BufferStockRules(Rule.OPEN, Rule.OPEN);
    static final Codec<BufferStockRules> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Rule.CODEC.optionalFieldOf("left", Rule.OPEN).forGetter(BufferStockRules::left),
            Rule.CODEC.optionalFieldOf("right", Rule.OPEN).forGetter(BufferStockRules::right)
    ).apply(builder, BufferStockRules::new));
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<BufferStockRules>> CARRIED =
            COMPONENTS.registerComponentType("buffer_stock_rules", builder -> builder.persistent(CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RELEASING =
            COMPONENTS.registerComponentType("buffer_releasing", builder -> builder.persistent(Codec.intRange(0, 3)));

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }

    Rule bay(int index) {
        return index == 0 ? left : right;
    }

    BufferStockRules withBay(int index, Rule rule) {
        return index == 0 ? new BufferStockRules(rule, right) : new BufferStockRules(left, rule);
    }

    boolean isOpen() {
        return !left.hasSettings() && !right.hasSettings();
    }

    record Rule(Quota shared, boolean batchMode, boolean perSlot, boolean itemOnly, List<Quota> slots) {
        private static final List<Quota> EMPTY_SLOTS = Collections.nCopies(SLOTS_PER_BAY, Quota.OPEN);
        static final Rule OPEN = new Rule(Quota.OPEN, false, false, false, EMPTY_SLOTS);
        static final Codec<Rule> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                Quota.FIELDS.forGetter(Rule::shared),
                Codec.BOOL.optionalFieldOf("batch_mode", false).forGetter(Rule::batchMode),
                Codec.BOOL.optionalFieldOf("per_slot", false).forGetter(Rule::perSlot),
                Codec.BOOL.optionalFieldOf("item_only", false).forGetter(Rule::itemOnly),
                Quota.FIELDS.codec().listOf(SLOTS_PER_BAY, SLOTS_PER_BAY).optionalFieldOf("slots", EMPTY_SLOTS).forGetter(Rule::slots)
        ).apply(builder, Rule::new));

        Rule {
            slots = List.copyOf(slots);
        }

        boolean hasSettings() {
            return perSlot || itemOnly || shared.hasSample() || slots.stream().anyMatch(Quota::hasSample);
        }

        boolean hasActiveSample() {
            return perSlot ? slots.stream().anyMatch(Quota::hasSample) : shared.hasSample();
        }

        Quota quota(int index) {
            return index < 0 ? shared : slots.get(index);
        }

        Quota activeQuota(int slot) {
            return quota(perSlot ? slot : -1);
        }

        Rule withQuota(int index, Quota quota) {
            if (index < 0) {
                return new Rule(quota, batchMode, perSlot, itemOnly, slots);
            }
            var updated = new ArrayList<>(slots);
            updated.set(index, quota);
            return new Rule(shared, batchMode, perSlot, itemOnly, updated);
        }

        Rule withBatchMode(boolean batch) {
            return new Rule(shared, batch, perSlot, itemOnly, slots);
        }

        Rule withPerSlot(boolean enabled) {
            return new Rule(shared, batchMode, enabled, itemOnly, slots);
        }

        Rule withItemOnly(boolean enabled) {
            return new Rule(shared, batchMode, perSlot, enabled, slots);
        }

        boolean accepts(int slot, ItemStack stack) {
            return activeQuota(slot).accepts(stack, perSlot && itemOnly);
        }
    }

    record Quota(ItemStack sample, int target) {
        static final Quota OPEN = new Quota(ItemStack.EMPTY, 0);
        static final MapCodec<Quota> FIELDS = RecordCodecBuilder.mapCodec(builder -> builder.group(
                ItemStack.SINGLE_ITEM_CODEC.optionalFieldOf("sample").forGetter(quota -> Optional.of(quota.sample).filter(stack -> !stack.isEmpty())),
                Codec.intRange(0, MAX_TARGET).optionalFieldOf("target", 0).forGetter(Quota::target)
        ).apply(builder, (sample, target) -> new Quota(sample.orElse(ItemStack.EMPTY), target)));

        Quota {
            sample = sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1);
            target = sample.isEmpty() ? 0 : Math.clamp(target, 0, MAX_TARGET);
        }

        static Quota limited(ItemStack sample, int target, boolean perSlot) {
            return new Quota(sample, Math.clamp(target, 0, sample.getMaxStackSize() * (perSlot ? 1 : SLOTS_PER_BAY)));
        }

        boolean hasSample() {
            return !sample.isEmpty();
        }

        boolean accepts(ItemStack stack, boolean itemOnly) {
            return !hasSample() || (itemOnly ? ItemStack.isSameItem(sample, stack) : ItemStack.isSameItemSameComponents(sample, stack));
        }
    }
}
