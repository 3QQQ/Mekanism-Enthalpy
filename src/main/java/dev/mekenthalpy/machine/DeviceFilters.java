package dev.mekenthalpy.machine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

record DeviceFilters(List<ItemStack> items, List<FluidStack> fluids, int flags) {
    static final int SAMPLES = 2;
    static final int MAX_FLUID_SAMPLES = 15;
    static final int ITEM_ALLOW = 1;
    static final int FLUID_ALLOW = 2;
    static final int EXACT = 4;
    static final DeviceFilters OPEN = new DeviceFilters(List.of(), List.of(), 0);
    static final Codec<DeviceFilters> CODEC = RecordCodecBuilder.create(builder -> builder.group(
            ItemStack.OPTIONAL_CODEC.listOf(0, SAMPLES).optionalFieldOf("items", List.of()).forGetter(DeviceFilters::items),
            FluidStack.OPTIONAL_CODEC.listOf(0, MAX_FLUID_SAMPLES).optionalFieldOf("fluids", List.of()).forGetter(DeviceFilters::fluids),
            Codec.intRange(0, 7).optionalFieldOf("flags", 0).forGetter(DeviceFilters::flags)
    ).apply(builder, DeviceFilters::new));
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<DeviceFilters>> CARRIED =
            COMPONENTS.registerComponentType("device_filters", builder -> builder.persistent(CODEC));

    DeviceFilters {
        var itemCopies = new ArrayList<ItemStack>(SAMPLES);
        var fluidCopies = new ArrayList<FluidStack>(fluids.size());
        for (int i = 0; i < SAMPLES; i++) {
            itemCopies.add(i < items.size() ? items.get(i).copyWithCount(1) : ItemStack.EMPTY);
        }
        for (int i = 0; i < Math.max(SAMPLES, fluids.size()); i++) {
            fluidCopies.add(i < fluids.size() ? fluids.get(i).copyWithAmount(1) : FluidStack.EMPTY);
        }
        items = List.copyOf(itemCopies);
        fluids = List.copyOf(fluidCopies);
    }

    boolean accepts(ItemStack stack) {
        boolean matches = items.stream().anyMatch(sample -> !sample.isEmpty() && ((flags & EXACT) != 0
                ? ItemStack.isSameItemSameComponents(sample, stack) : sample.is(stack.getItem())));
        return ((flags & ITEM_ALLOW) != 0) == matches;
    }

    boolean accepts(FluidStack stack, int samples) {
        boolean matches = fluids.stream().limit(samples).anyMatch(sample -> !sample.isEmpty() && ((flags & EXACT) != 0
                ? FluidStack.isSameFluidSameComponents(sample, stack) : sample.is(stack.getFluid())));
        return ((flags & FLUID_ALLOW) != 0) == matches;
    }

    DeviceFilters withItem(int index, ItemStack stack) {
        var copy = new ArrayList<>(items);
        copy.set(index, stack);
        return new DeviceFilters(copy, fluids, flags);
    }

    DeviceFilters withFluid(int index, FluidStack stack) {
        var copy = new ArrayList<>(fluids);
        while (copy.size() <= index) {
            copy.add(FluidStack.EMPTY);
        }
        copy.set(index, stack);
        return new DeviceFilters(items, copy, flags);
    }

    FluidStack fluidAt(int index) {
        return index < fluids.size() ? fluids.get(index) : FluidStack.EMPTY;
    }

    DeviceFilters withFlags(int flags) {
        return new DeviceFilters(items, fluids, flags);
    }

    static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
