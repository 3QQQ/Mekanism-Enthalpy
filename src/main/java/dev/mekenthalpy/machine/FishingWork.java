package dev.mekenthalpy.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

record FishingWork(int elapsed, int duration, ItemStack cycleBait, List<ItemStack> pending, ItemStack pendingCost) {
    static final int MAX_DURATION = 4_800;
    static final FishingWork EMPTY = new FishingWork(0, 0, ItemStack.EMPTY, List.of(), ItemStack.EMPTY);
    static final Codec<FishingWork> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            Codec.intRange(0, MAX_DURATION).optionalFieldOf("elapsed", 0).forGetter(FishingWork::elapsed),
            Codec.intRange(0, MAX_DURATION).optionalFieldOf("duration", 0).forGetter(FishingWork::duration),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("cycle_bait", ItemStack.EMPTY).forGetter(FishingWork::cycleBait),
            ItemStack.STRICT_CODEC.listOf().optionalFieldOf("pending", List.of()).forGetter(FishingWork::pending),
            ItemStack.OPTIONAL_CODEC.optionalFieldOf("pending_cost", ItemStack.EMPTY).forGetter(FishingWork::pendingCost)
    ).apply(builder, FishingWork::new));
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<FishingWork>> CARRIED =
            COMPONENTS.registerComponentType("fishing_work", builder -> builder.persistent(CODEC));

    FishingWork {
        elapsed = Math.min(elapsed, duration);
        cycleBait = cycleBait.copyWithCount(1);
        pending = pending.stream().map(ItemStack::copy).toList();
        pendingCost = pending.isEmpty() ? ItemStack.EMPTY : pendingCost.copyWithCount(1);
    }

    boolean isEmpty() {
        return elapsed == 0 && pending.isEmpty();
    }

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
