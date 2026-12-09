package dev.mekenthalpy.integration.mekanism;

import java.util.ArrayList;
import java.util.Collections;

import mekanism.common.Mekanism;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeFactoryType;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tier.FactoryTier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Mekanism's item-only crushing, enriching and combining inventory layouts.
 */
public record NativeItemFactory(FactoryType type, int lines) {
    public static boolean isSingle(BlockState state) {
        return singleType(state) != null;
    }

    @Nullable
    private static FactoryType singleType(BlockState state) {
        if (state.is(MekanismBlocks.CRUSHER.get())) return FactoryType.CRUSHING;
        if (state.is(MekanismBlocks.ENRICHMENT_CHAMBER.get())) return FactoryType.ENRICHING;
        if (state.is(MekanismBlocks.COMBINER.get())) return FactoryType.COMBINING;
        return null;
    }

    @Nullable
    public static NativeItemFactory of(BlockState state) {
        var single = singleType(state);
        if (single != null) return new NativeItemFactory(single, 1);
        var family = Attribute.get(state, AttributeFactoryType.class);
        if (family == null || state.getBlockHolder().unwrapKey().filter(key -> key.location().getNamespace().equals(Mekanism.MODID)).isEmpty())
            return null;
        var tier = Attribute.get(state, AttributeTier.class);
        if (tier == null || !(tier.tier() instanceof FactoryTier factory)) return null;
        return switch (family.getFactoryType()) {
            case CRUSHING, ENRICHING, COMBINING -> new NativeItemFactory(family.getFactoryType(), factory.processes);
            default -> null;
        };
    }

    public boolean upgradesTo(@Nullable NativeItemFactory next) {
        return next != null && type == next.type && next.lines == lines + 2;
    }

    public int input(int lane) {
        return 2 * lane;
    }

    private int output(int lane) {
        return lines == 1 && type == FactoryType.COMBINING ? 2 : input(lane) + 1;
    }

    public int secondary() {
        return lines == 1 ? 1 : 2 * lines;
    }

    private int slots() {
        return 2 * lines + (type == FactoryType.COMBINING ? 2 : 1);
    }

    public boolean transferInventory(ItemStack source, ItemStack product, NativeItemFactory next) {
        var stored = source.get(MekanismDataComponents.ATTACHED_ITEMS);
        if (stored == null || stored.containers().stream().allMatch(ItemStack::isEmpty)) return true;
        if (stored.size() != slots()) return false;
        var preset = product.get(MekanismDataComponents.ATTACHED_ITEMS);
        var contents = new ArrayList<>(Collections.nCopies(next.slots(), ItemStack.EMPTY));
        if (preset != null && preset.containers().stream().anyMatch(stack -> !stack.isEmpty())) {
            if (preset.size() != contents.size()) return false;
            Collections.copy(contents, preset.containers());
        }
        // Native factories register input/output pairs, followed by the shared reagent and charging slots.
        for (int i = 0; i < slots(); i++) {
            var stack = stored.get(i);
            if (stack.isEmpty()) continue;
            int target;
            if (i == slots() - 1) target = next.slots() - 1;
            else if (type == FactoryType.COMBINING && i == secondary()) target = next.secondary();
            else if (lines == 1 && i == output(0)) target = next.output(0);
            else target = i;
            var existing = contents.get(target);
            if (!existing.isEmpty() && (!ItemStack.isSameItemSameComponents(existing, stack)
                    || stack.getCount() > existing.getMaxStackSize() - existing.getCount())) return false;
            contents.set(target, stack.copyWithCount(stack.getCount() + existing.getCount()));
        }
        product.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(contents));
        return true;
    }
}
