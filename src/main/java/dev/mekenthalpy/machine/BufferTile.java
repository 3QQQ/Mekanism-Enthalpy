package dev.mekenthalpy.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.functions.ConstantPredicates;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableItemStack;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

public final class BufferTile extends EnthalpyConfigurableTile {
    public static final int CAPACITY_PER_TANK = 16_000;
    public static final int FLUID_EJECT_RATE = 250;
    private static final String STOCK_RULES = "mekenthalpy_buffer_stock_rules";
    private static final String RELEASING = "mekenthalpy_buffer_releasing";
    private List<List<IInventorySlot>> bays;
    private List<IExtendedFluidTank> reservoirs;
    private BufferStockRules stockRules = BufferStockRules.EMPTY;
    private int releasing;

    public BufferTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var transmission = variant().transmission();
        var config = configComponent.getConfig(transmission);
        if (variant() == BufferBlocks.Variant.FLUIDS) {
            config.addSlotInfo(DataType.INPUT_1, new FluidSlotInfo(true, false, tank(0)));
            config.addSlotInfo(DataType.OUTPUT_1, new FluidSlotInfo(false, true, tank(0)));
            config.addSlotInfo(DataType.INPUT_2, new FluidSlotInfo(true, false, tank(1)));
            config.addSlotInfo(DataType.OUTPUT_2, new FluidSlotInfo(false, true, tank(1)));
        } else {
            config.addSlotInfo(DataType.INPUT_1, new InventorySlotInfo(true, false, bays.getFirst()));
            config.addSlotInfo(DataType.OUTPUT_1, new InventorySlotInfo(false, true, bays.getFirst()));
            config.addSlotInfo(DataType.INPUT_2, new InventorySlotInfo(true, false, bays.getLast()));
            config.addSlotInfo(DataType.OUTPUT_2, new InventorySlotInfo(false, true, bays.getLast()));
        }
        config.setDataType(DataType.INPUT_1, RelativeSide.LEFT);
        config.setDataType(DataType.OUTPUT_1, RelativeSide.FRONT);
        config.setDataType(DataType.INPUT_2, RelativeSide.RIGHT);
        config.setDataType(DataType.OUTPUT_2, RelativeSide.BACK);
        ejectorComponent = new TileComponentEjector(this, () -> 0L, () -> FLUID_EJECT_RATE)
                .setOutputData(configComponent, transmission)
                .setCanEject(resource -> canFunction());
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        if (variant() != BufferBlocks.Variant.ITEMS) {
            return super.getInitialInventory(listener);
        }
        var holder = InventorySlotHelper.forSideWithConfig(this);
        List<List<IInventorySlot>> built = new ArrayList<>(2);
        for (int bay = 0; bay < 2; bay++) {
            List<IInventorySlot> slots = new ArrayList<>(BufferStockRules.SLOTS_PER_BAY);
            for (int index = 0; index < BufferStockRules.SLOTS_PER_BAY; index++) {
                var slot = new StockSlot(bay, index, listener);
                slots.add(slot);
                holder.addSlot(slot);
            }
            built.add(List.copyOf(slots));
        }
        bays = List.copyOf(built);
        return holder.build();
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        if (variant() != BufferBlocks.Variant.FLUIDS) {
            return super.getInitialFluidTanks(listener);
        }
        var holder = FluidTankHelper.forSideWithConfig(this);
        reservoirs = List.of(holder.addTank(BasicFluidTank.create(CAPACITY_PER_TANK, listener)),
                holder.addTank(BasicFluidTank.create(CAPACITY_PER_TANK, listener)));
        return holder.build();
    }

    public BufferBlocks.Variant variant() {
        return ((BufferBlocks.BufferBlock) getBlockHolder().value()).variant();
    }

    public IExtendedFluidTank tank(int index) {
        return reservoirs.get(index);
    }

    public ItemStack stockFilter(int bay) {
        return stockFilter(bay, -1);
    }

    public ItemStack stockFilter(int bay, int slot) {
        return stockRules.bay(bay).quota(slot).sample().copy();
    }

    public int stockTarget(int bay) {
        return stockTarget(bay, -1);
    }

    public int stockTarget(int bay, int slot) {
        return stockRules.bay(bay).quota(slot).target();
    }

    public boolean stockPerSlot(int bay) {
        return stockRules.bay(bay).perSlot();
    }

    public boolean stockItemOnly(int bay) {
        return stockRules.bay(bay).itemOnly();
    }

    public boolean stockConfigured(int bay) {
        return stockRules.bay(bay).hasActiveSample();
    }

    public boolean stockBatchMode(int bay) {
        return stockConfigured(bay) && stockRules.bay(bay).batchMode();
    }

    public boolean stockReleasing(int bay) {
        return stockBatchMode(bay) && (releasing & (1 << bay)) != 0;
    }

    public int stockCount(int bay) {
        int count = 0;
        for (var slot : bays.get(bay)) {
            count += slot.getCount();
        }
        return count;
    }

    public int stockCount(int bay, int slot) {
        return slot < 0 ? stockCount(bay) : bays.get(bay).get(slot).getCount();
    }

    public boolean configureStock(int bay, ItemStack sample, int target) {
        return configureStock(bay, -1, sample, target);
    }

    public boolean configureStock(int bay, int slot, ItemStack sample, int target) {
        if (!canConfigureStock(bay) || slot < -1 || slot >= BufferStockRules.SLOTS_PER_BAY || (slot >= 0) != stockPerSlot(bay)) {
            return false;
        }
        var quota = BufferStockRules.Quota.limited(sample, target, slot >= 0);
        return applyRule(bay, stockRules.bay(bay).withQuota(slot, quota));
    }

    public boolean configurePerSlot(int bay, boolean perSlot) {
        if (!canConfigureStock(bay)) {
            return false;
        }
        var rule = stockRules.bay(bay).withPerSlot(perSlot);
        if (stockBatchMode(bay) && stockCount(bay) > 0 && !rule.hasActiveSample()) {
            // Changing the layout alone must not open the output of a pending batch.
            if (!perSlot) {
                return false;
            }
            rule = seedSlotTargets(bay, rule);
        }
        return applyRule(bay, rule);
    }

    private BufferStockRules.Rule seedSlotTargets(int bay, BufferStockRules.Rule rule) {
        var sample = rule.shared().sample();
        int limit = sample.getMaxStackSize();
        int remaining = rule.shared().target();
        int[] targets = new int[BufferStockRules.SLOTS_PER_BAY];
        for (int slot = 0; slot < targets.length; slot++) {
            targets[slot] = Math.min(Math.min(stockCount(bay, slot), limit), remaining);
            remaining -= targets[slot];
        }
        for (int slot = 0; slot < targets.length; slot++) {
            int extra = Math.min(limit - targets[slot], remaining);
            targets[slot] += extra;
            remaining -= extra;
            if (targets[slot] > 0 || stockCount(bay, slot) > 0) {
                rule = rule.withQuota(slot, new BufferStockRules.Quota(sample, targets[slot]));
            }
        }
        return rule;
    }

    public boolean configureItemOnly(int bay, boolean itemOnly) {
        return canConfigureStock(bay) && stockPerSlot(bay) && applyRule(bay, stockRules.bay(bay).withItemOnly(itemOnly));
    }

    private boolean applyRule(int bay, BufferStockRules.Rule rule) {
        if (!stockMatches(bay, rule)) {
            return false;
        }
        stockRules = stockRules.withBay(bay, rule.hasActiveSample() ? rule : rule.withBatchMode(false));
        refreshBatch(bay);
        setChanged();
        return true;
    }

    public boolean configureBatchMode(int bay, boolean batch) {
        return canConfigureStock(bay) && stockConfigured(bay) && applyRule(bay, stockRules.bay(bay).withBatchMode(batch));
    }

    private boolean canConfigureStock(int bay) {
        return getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !isRemoved()
                && variant() == BufferBlocks.Variant.ITEMS && bay >= 0 && bay < bays.size();
    }

    private void refreshBatch(int bay) {
        if (!(getLevel() instanceof ServerLevel) || bays == null) {
            return;
        }
        int bit = 1 << bay;
        var rule = stockRules.bay(bay);
        int next = releasing & ~bit;
        if (stockBatchMode(bay)) {
            int count = stockCount(bay);
            if (count > 0 && (stockReleasing(bay) || batchReady(bay, rule, count))) {
                next |= bit;
            }
        }
        if (next != releasing) {
            releasing = next;
            setChanged();
        }
    }

    private boolean batchReady(int bay, BufferStockRules.Rule rule, int count) {
        if (!rule.perSlot()) {
            return rule.shared().target() > 0 && count >= rule.shared().target();
        }
        boolean anyTarget = false;
        for (int slot = 0; slot < BufferStockRules.SLOTS_PER_BAY; slot++) {
            int target = rule.quota(slot).target();
            if (target > 0) {
                anyTarget = true;
                if (stockCount(bay, slot) < target) {
                    return false;
                }
            }
        }
        return anyTarget;
    }

    @Override
    protected boolean onUpdateServer() {
        if (bays != null && (stockBatchMode(0) || stockBatchMode(1))) {
            refreshBatch(0);
            refreshBatch(1);
        }
        return super.onUpdateServer();
    }

    private boolean stockMatches(int bay, BufferStockRules.Rule rule) {
        for (int slot = 0; slot < BufferStockRules.SLOTS_PER_BAY; slot++) {
            var stack = bays.get(bay).get(slot).getStack();
            if (!stack.isEmpty() && !rule.accepts(slot, stack)) {
                return false;
            }
        }
        return true;
    }

    private boolean canStock(int bay, int slot, ItemStack stack) {
        var rule = stockRules.bay(bay);
        return (!rule.perSlot() || rule.activeQuota(slot).hasSample()) && rule.accepts(slot, stack);
    }

    @Override
    public CompoundTag getConfigurationData(HolderLookup.Provider registries, Player player) {
        var data = super.getConfigurationData(registries, player);
        if (variant() == BufferBlocks.Variant.ITEMS) {
            data.put(STOCK_RULES, encodeStock(registries));
        }
        return data;
    }

    @Override
    public void setConfigurationData(HolderLookup.Provider registries, Player player, CompoundTag data) {
        super.setConfigurationData(registries, player, data);
        if (variant() == BufferBlocks.Variant.ITEMS && data.contains(STOCK_RULES)) {
            decodeStock(registries, data.get(STOCK_RULES)).ifPresent(rules -> {
                if (stockMatches(0, rules.left()) && stockMatches(1, rules.right())) {
                    stockRules = rules;
                    refreshBatch(0);
                    refreshBatch(1);
                    setChanged();
                } else {
                    player.displayClientMessage(Component.translatable("message.mekenthalpy.redprint.stock_blocked"), false);
                }
            });
        }
    }

    private Tag encodeStock(HolderLookup.Provider registries) {
        return BufferStockRules.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stockRules).getOrThrow();
    }

    private static Optional<BufferStockRules> decodeStock(HolderLookup.Provider registries, Tag data) {
        return BufferStockRules.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), data).result();
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        if (variant() == BufferBlocks.Variant.ITEMS) {
            for (int bay = 0; bay < 2; bay++) {
                int index = bay;
                menu.track(SyncableBoolean.create(() -> stockPerSlot(index),
                        enabled -> stockRules = stockRules.withBay(index, stockRules.bay(index).withPerSlot(enabled))));
                menu.track(SyncableBoolean.create(() -> stockItemOnly(index),
                        enabled -> stockRules = stockRules.withBay(index, stockRules.bay(index).withItemOnly(enabled))));
                menu.track(SyncableBoolean.create(() -> stockRules.bay(index).batchMode(),
                        batch -> stockRules = stockRules.withBay(index, stockRules.bay(index).withBatchMode(batch))));
                for (int slot = -1; slot < BufferStockRules.SLOTS_PER_BAY; slot++) {
                    int selected = slot;
                    menu.track(SyncableItemStack.create(() -> stockFilter(index, selected), sample -> syncQuota(index, selected,
                            new BufferStockRules.Quota(sample, stockTarget(index, selected)))));
                    menu.track(SyncableInt.create(() -> stockTarget(index, selected), target -> syncQuota(index, selected,
                            new BufferStockRules.Quota(stockFilter(index, selected), target))));
                }
            }
            menu.track(SyncableInt.create(() -> releasing, value -> releasing = value));
        }
    }

    private void syncQuota(int bay, int slot, BufferStockRules.Quota quota) {
        stockRules = stockRules.withBay(bay, stockRules.bay(bay).withQuota(slot, quota));
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (variant() == BufferBlocks.Variant.ITEMS && !stockRules.isOpen()) {
            tag.put(STOCK_RULES, encodeStock(registries));
            if (releasing != 0) {
                tag.putInt(RELEASING, releasing);
            }
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (variant() == BufferBlocks.Variant.ITEMS) {
            stockRules = tag.contains(STOCK_RULES)
                    ? decodeStock(registries, tag.get(STOCK_RULES)).orElse(BufferStockRules.EMPTY)
                    : BufferStockRules.EMPTY;
            releasing = tag.getInt(RELEASING) & 3;
            refreshBatch(0);
            refreshBatch(1);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (variant() == BufferBlocks.Variant.ITEMS && !stockRules.isOpen()) {
            builder.set(BufferStockRules.CARRIED.get(), stockRules);
            if (releasing != 0) {
                builder.set(BufferStockRules.RELEASING.get(), releasing);
            }
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        if (variant() == BufferBlocks.Variant.ITEMS) {
            stockRules = input.getOrDefault(BufferStockRules.CARRIED.get(), BufferStockRules.EMPTY);
            releasing = input.getOrDefault(BufferStockRules.RELEASING.get(), 0);
            refreshBatch(0);
            refreshBatch(1);
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove(STOCK_RULES);
        tag.remove(RELEASING);
    }

    private final class StockSlot extends BasicInventorySlot {
        private final int bay;
        private final int index;

        private StockSlot(int bay, int index, IContentsListener listener) {
            super((stack, automation) -> automation == AutomationType.MANUAL || !stockBatchMode(bay) || stockReleasing(bay),
                    (stack, automation) -> !stockReleasing(bay) && canStock(bay, index, stack),
                    ConstantPredicates.alwaysTrue(), listener, 42 + bay * 56 + index % 2 * 18, 22 + index / 2 * 18);
            this.bay = bay;
            this.index = index;
        }

        @Override
        public void onContentsChanged() {
            super.onContentsChanged();
            if (stockBatchMode(bay)) {
                refreshBatch(bay);
            }
        }

        @Override
        public int getLimit(ItemStack stack) {
            var rule = stockRules.bay(bay);
            var quota = rule.activeQuota(index);
            if (!quota.hasSample()) {
                if (rule.perSlot()) {
                    return getCount();
                }
                return super.getLimit(stack);
            }
            if (!stack.isEmpty() && !rule.accepts(index, stack)) {
                return 0;
            }
            if (stockReleasing(bay)) {
                return getCount();
            }
            if (rule.perSlot()) {
                return Math.max(getCount(), Math.min(quota.target(), super.getLimit(stack)));
            }
            int physicalLimit = super.getLimit(quota.sample());
            int remaining = Math.max(0, quota.target() - stockCount(bay));
            var slots = bays.get(bay);
            // Each slot gets a disjoint share of the bay's free space for MEK's in-flight prediction.
            for (int slot = 0; slot < index && remaining > 0; slot++) {
                remaining = Math.max(0, remaining - Math.max(0, physicalLimit - slots.get(slot).getStack().getCount()));
            }
            return getStack().getCount() + Math.min(remaining, Math.max(0, physicalLimit - getStack().getCount()));
        }
    }
}
