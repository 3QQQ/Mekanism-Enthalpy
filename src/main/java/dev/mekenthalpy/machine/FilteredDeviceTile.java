package dev.mekenthalpy.machine;

import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableFluidStack;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public abstract class FilteredDeviceTile extends EnthalpyConfigurableTile {
    private static final String FILTER_KEY = "mekenthalpy_device_filters";
    public static final int FILTER_SAMPLES = DeviceFilters.SAMPLES;
    private DeviceFilters filters = DeviceFilters.OPEN;

    FilteredDeviceTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
    }

    public boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && filters.accepts(stack);
    }

    public boolean accepts(FluidStack stack) {
        return !stack.isEmpty() && filters.accepts(stack, fluidFilterSamples());
    }

    public boolean hasFluidFilters() {
        return false;
    }

    public boolean hasItemFilters() {
        return true;
    }

    public int fluidFilterSamples() {
        return hasFluidFilters() ? FILTER_SAMPLES : 0;
    }

    public ItemStack filterItem(int slot) {
        return filters.items().get(slot).copy();
    }

    public FluidStack filterFluid(int slot) {
        return filters.fluidAt(slot).copy();
    }

    public int filterFlags() {
        return filters.flags();
    }

    public void setFilterItem(int slot, ItemStack stack) {
        if (getLevel() instanceof ServerLevel && hasItemFilters() && slot >= 0 && slot < FILTER_SAMPLES) {
            filters = filters.withItem(slot, stack);
            setChanged();
        }
    }

    public void setFilterFluid(int slot, FluidStack stack) {
        if (getLevel() instanceof ServerLevel && slot >= 0 && slot < fluidFilterSamples()) {
            filters = filters.withFluid(slot, stack);
            setChanged();
        }
    }

    public void toggleFilterMode(int flag) {
        boolean supported = (flag == DeviceFilters.ITEM_ALLOW && hasItemFilters())
                || (flag == DeviceFilters.FLUID_ALLOW && hasFluidFilters())
                || (flag == DeviceFilters.EXACT && (hasItemFilters() || hasFluidFilters()));
        if (getLevel() instanceof ServerLevel && supported) {
            filters = filters.withFlags(filters.flags() ^ flag);
            setChanged();
        }
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableInt.create(this::filterFlags, flags -> filters = filters.withFlags(flags)));
        for (int i = 0; i < FILTER_SAMPLES; i++) {
            int slot = i;
            if (hasItemFilters()) {
                menu.track(SyncableItemStack.create(() -> filterItem(slot), stack -> filters = filters.withItem(slot, stack)));
            }
        }
        for (int i = 0; i < fluidFilterSamples(); i++) {
            int slot = i;
            menu.track(SyncableFluidStack.create(() -> filterFluid(slot), stack -> filters = filters.withFluid(slot, stack)));
        }
    }

    @Override
    public CompoundTag getConfigurationData(HolderLookup.Provider registries, Player player) {
        var tag = super.getConfigurationData(registries, player);
        writeFilter(registries, tag);
        return tag;
    }

    @Override
    public void setConfigurationData(HolderLookup.Provider registries, Player player, CompoundTag tag) {
        super.setConfigurationData(registries, player, tag);
        readFilter(registries, tag);
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeFilter(registries, tag);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        filters = DeviceFilters.OPEN;
        readFilter(registries, tag);
    }

    private void writeFilter(HolderLookup.Provider registries, CompoundTag tag) {
        tag.put(FILTER_KEY, DeviceFilters.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), filters).getOrThrow());
    }

    private void readFilter(HolderLookup.Provider registries, CompoundTag tag) {
        if (tag.contains(FILTER_KEY)) {
            DeviceFilters.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag.get(FILTER_KEY))
                    .result().ifPresent(value -> filters = value);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(DeviceFilters.CARRIED.get(), filters);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        filters = input.getOrDefault(DeviceFilters.CARRIED.get(), DeviceFilters.OPEN);
    }
}
