package dev.mekenthalpy.duct;

import dev.mekenthalpy.duct.DuctNetwork.Port;
import dev.mekenthalpy.duct.Ducts.Medium;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import mekanism.api.Action;
import mekanism.api.energy.IStrictEnergyHandler;
import mekanism.common.integration.energy.EnergyCompatUtils;
import mekanism.common.util.text.EnergyDisplay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

public final class DuctTile extends BlockEntity {
    final Medium medium;
    final DuctNetwork[] networks = new DuctNetwork[Medium.values().length];
    private final boolean powered;
    Direction face;
    boolean refresh;
    private ItemStack module = ItemStack.EMPTY;
    private ItemStack filter = ItemStack.EMPTY;
    private int step, slotCursor;
    private final int[] used = new int[6 * Medium.values().length];
    private long budgetTick = Long.MIN_VALUE;
    private Cargo pending;
    private BlockPos origin;
    // A capability may synchronously call back via another mod's forwarding block.
    private static final ThreadLocal<Boolean> MOVING = ThreadLocal.withInitial(() -> false);

    private final ItemStack[] covers = new ItemStack[]{ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
          ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
    public static final net.neoforged.neoforge.client.model.data.ModelProperty<java.util.List<BlockState>> COVER_MODELS =
          new net.neoforged.neoforge.client.model.data.ModelProperty<>();
    public static final net.neoforged.neoforge.client.model.data.ModelProperty<Integer> ATTACHMENT_MODEL =
          new net.neoforged.neoforge.client.model.data.ModelProperty<>();
    private int clientAttachment;
    private int attachmentVisual() {
        int code = module.is(Ducts.SERVO.get()) ? 1 : module.is(Ducts.TURBO.get()) ? 2
              : module.is(Ducts.RETRIEVER.get()) ? 3 : module.is(Ducts.REGULATOR.get()) ? 4
              : module.is(Ducts.DISTRIBUTOR.get()) ? 5 : module.is(Ducts.STOP.get()) ? 6 : 0;
        return code | (filter.isEmpty() ? 0 : 8);
    }

    public boolean covered(Direction side) { return !covers[side.ordinal()].isEmpty(); }

    public BlockState coverMaterial(Direction side) { return DuctCover.material(covers[side.ordinal()]); }

    public boolean attachCover(Direction side, ItemStack stack) {
        if (level == null || level.isClientSide || side == null || covered(side) || isRemoved()
              || !DuctCover.usable(DuctCover.material(stack))) return false;
        covers[side.ordinal()] = stack.copyWithCount(1);
        coversChanged();
        return true;
    }

    public ItemStack detachCover(Direction side) {
        if (level == null || level.isClientSide || side == null || !covered(side)) return ItemStack.EMPTY;
        var result = covers[side.ordinal()];
        covers[side.ordinal()] = ItemStack.EMPTY;
        coversChanged();
        return result;
    }

    private boolean hasCovers() {
        for (var cover : covers) if (!cover.isEmpty()) return true;
        return false;
    }

    private void coversChanged() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    private CompoundTag coverData(HolderLookup.Provider registries) {
        var data = new CompoundTag();
        for (var side : Direction.values()) {
            var cover = covers[side.ordinal()];
            if (!cover.isEmpty()) data.put(side.getName(), cover.save(registries));
        }
        return data;
    }

    private void loadCovers(CompoundTag data, HolderLookup.Provider registries) {
        for (var side : Direction.values()) {
            var stack = ItemStack.parseOptional(registries, data.getCompound(side.getName()));
            covers[side.ordinal()] = stack.is(Ducts.COVER.get()) ? stack.copyWithCount(1) : ItemStack.EMPTY;
        }
    }

    @Override
    public net.neoforged.neoforge.client.model.data.ModelData getModelData() {
        var data = net.neoforged.neoforge.client.model.data.ModelData.builder()
              .with(ATTACHMENT_MODEL, level != null && level.isClientSide ? clientAttachment : attachmentVisual());
        if (hasCovers()) data.with(COVER_MODELS, java.util.Arrays.stream(covers).map(DuctCover::material).toList());
        return data.build();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.put("covers", coverData(registries));
        tag.putInt("attachment", attachmentVisual());
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection,
          net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        loadCovers(tag.getCompound("covers"), registries);
        clientAttachment = tag.getInt("attachment");
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    DuctTile(BlockPos pos, BlockState state) {
        super(Ducts.TILE.get(), pos, state);
        var duct = (DuctBlock) state.getBlock();
        medium = duct.medium;
        powered = duct.powered;
    }

    record Cargo(ItemStack item, FluidStack fluid, int count) {
        Medium channel() { return !item.isEmpty() ? Medium.ITEM : !fluid.isEmpty() ? Medium.FLUID : Medium.ENERGY; }
        Cargo limit(int max) { return new Cargo(item, fluid, Math.min(count, max)); }
        Cargo remainder(int sent) { return sent >= count ? null : new Cargo(item, fluid, count - sent); }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!level.isClientSide) refreshSoon();
    }

    @Override
    public void setRemoved() {
        invalidateChannels();
        java.util.Arrays.fill(networks, null);
        super.setRemoved();
    }

    private void invalidateChannels() {
        for (var graph : networks) if (graph != null) graph.valid = false;
    }

    void invalidateGraph() {
        invalidateChannels();
        for (var side : Direction.values()) {
            var pos = worldPosition.relative(side);
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof DuctTile other) {
                other.invalidateChannels();
            }
        }
    }

    void refreshSoon() {
        invalidateChannels();
        refresh = true;
        level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    private void changedPort() {
        setChanged();
        invalidateGraph();
        refreshSoon();
        level.invalidateCapabilities(worldPosition);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        coversChanged();
    }

    boolean closed(Direction side) { return face == side && module.is(Ducts.STOP.get()); }

    boolean carries(Medium type) {
        return type == medium || powered && type == Medium.ENERGY;
    }

    boolean exposes(Medium type, Direction side) {
        return carries(type) && side != null && !closed(side) && !isRemoved();
    }

    boolean connected(Direction side) {
        var pos = worldPosition.relative(side);
        if (closed(side) || !level.isLoaded(pos)) return false;
        if (level.getBlockEntity(pos) instanceof DuctTile other)
            return (other.carries(medium) || powered && other.carries(Medium.ENERGY)) && !other.closed(side.getOpposite());
        return handler(side, medium) != null || powered && handler(side, Medium.ENERGY) != null;
    }

    Object handler(Direction side, Medium channel) {
        var pos = worldPosition.relative(side);
        if (isRemoved() || !level.isLoaded(pos) || level.getBlockEntity(pos) instanceof DuctTile) return null;
        var opposite = side.getOpposite();
        return switch (channel) {
            case ITEM -> level.getCapability(Capabilities.ItemHandler.BLOCK, pos, opposite);
            case FLUID -> level.getCapability(Capabilities.FluidHandler.BLOCK, pos, opposite);
            case ENERGY -> EnergyCompatUtils.getStrictEnergyHandler(level, pos, null, null, opposite);
        };
    }

    boolean supports(ItemStack stack) {
        if (stack.getItem() instanceof IngressFilterItem card)
            return medium != Medium.ENERGY && (medium == Medium.ITEM) == (card.kind() == dev.mekenthalpy.item.filter.IngressFilter.Kind.ITEM);
        return stack.is(Ducts.SERVO.get()) || stack.is(Ducts.TURBO.get()) || stack.is(Ducts.RETRIEVER.get())
              || stack.is(Ducts.DISTRIBUTOR.get()) || stack.is(Ducts.REGULATOR.get()) || stack.is(Ducts.STOP.get());
    }

    public boolean attach(Direction side, ItemStack stack) {
        if (level == null || level.isClientSide || side == null || !supports(stack) || pending != null || face != null && face != side) return false;
        if (stack.getItem() instanceof IngressFilterItem) {
            if (!filter.isEmpty() || module.is(Ducts.STOP.get())) return false;
            filter = stack.copyWithCount(1);
        } else {
            if (!module.isEmpty() || stack.is(Ducts.STOP.get()) && !filter.isEmpty()) return false;
            module = stack.copyWithCount(1);
            step = module.is(Ducts.REGULATOR.get()) ? 1 : 0;
        }
        face = side;
        changedPort();
        return true;
    }

    public ItemStack detach() {
        if (level == null || level.isClientSide || face == null || pending != null) return ItemStack.EMPTY;
        ItemStack result;
        if (!filter.isEmpty()) {
            result = filter;
            filter = ItemStack.EMPTY;
        } else {
            result = module;
            module = ItemStack.EMPTY;
        }
        if (module.isEmpty()) face = null;
        changedPort();
        return result;
    }

    int priority(Direction side, Medium channel) {
        if (side == face && channel == medium && module.is(Ducts.DISTRIBUTOR.get())) return step == 0 ? 0 : 2;
        return 1;
    }

    public void adjust() {
        if (level == null || level.isClientSide || pending != null) return;
        if (module.is(Ducts.DISTRIBUTOR.get())) {
            step = step == 0 ? 1 : 0;
            invalidateChannels();
            setChanged();
        } else if (retrieve()) {
            step = (step + 1) % 7;
            setChanged();
        } else if (module.is(Ducts.REGULATOR.get())) {
            step = (step + 1) % 4;
            setChanged();
        }
    }

    public boolean canConfigure(Player player) {
        return level != null && !isRemoved() && level == player.level() && player.mayBuild()
              && !player.isSpectator() && player.distanceToSqr(worldPosition.getCenter()) <= 64
              && level.mayInteract(player, worldPosition);
    }

    public ItemStack filterPart() { return filter.copy(); }
    ItemStack modulePart() { return module.copy(); }

    public boolean editFilter(Player player, ItemStack expected, dev.mekenthalpy.item.filter.IngressFilter preset) {
        if (level == null || level.isClientSide || !canConfigure(player) || pending != null
              || !(filter.getItem() instanceof IngressFilterItem) || !ItemStack.matches(expected, filter)) return false;
        IngressFilterItem.write(filter, preset);
        setChanged();
        return true;
    }

    int portRate() { return face == null ? 0 : rate(face, medium); }
    int portMode() { return step; }
    int portFlags() { return (paused() ? 1 : 0) | (pending != null ? 2 : 0); }
    int portKind() { return module.is(Ducts.REGULATOR.get()) ? 1 : retrieve() ? 2 : module.is(Ducts.DISTRIBUTOR.get()) ? 3 : 0; }

    void describe(Player player) {
        if (face == null) {
            player.displayClientMessage(Component.translatable("tooltip.mekenthalpy.duct_use"), true);
            return;
        }
        Component name = (module.isEmpty() ? filter : module).getHoverName().copy();
        if (!filter.isEmpty() && !module.isEmpty()) name = name.copy().append(" + ").append(filter.getHoverName());
        if (module.is(Ducts.DISTRIBUTOR.get())) {
            name = name.copy().append(" · ").append(Component.translatable(step == 0 ?
                  "message.mekenthalpy.duct_first" : "message.mekenthalpy.duct_overflow"));
        } else if (retrieve()) {
            name = name.copy().append(" · ").append(step == 0 ? Component.translatable("message.mekenthalpy.duct_unlimited")
                  : Component.translatable("message.mekenthalpy.duct_target", targetDisplay()));
        }
        int rate = rate(face, medium);
        Component amount = switch (medium) {
            case ITEM -> Component.literal(Integer.toString(rate));
            case FLUID -> Component.literal(rate + " mB");
            case ENERGY -> EnergyDisplay.of(rate).getTextComponent();
        };
        player.displayClientMessage(Component.translatable("message.mekenthalpy.duct_status", name, amount,
              pending != null ? Component.translatable("message.mekenthalpy.duct_pending") :
              paused() ? Component.translatable("message.mekenthalpy.duct_paused") : Component.empty()), true);
    }

    private boolean servo() { return module.is(Ducts.SERVO.get()) || module.is(Ducts.TURBO.get()); }
    private boolean retrieve() { return module.is(Ducts.RETRIEVER.get()); }
    private boolean paused() {
        return !module.isEmpty() && level.hasNeighborSignal(worldPosition);
    }

    private boolean accepts(Direction side, Cargo cargo) {
        if (face != side) return true;
        if (closed(side)) return false;
        if (cargo.channel() != medium) return true;
        if (paused()) return false;
        if (filter.isEmpty()) return true;
        var rules = IngressFilterItem.read(filter);
        return medium == Medium.ITEM ? rules.admits(cargo.item) : rules.admits(cargo.fluid);
    }

    boolean source(Direction side, Medium channel) {
        return side != face || !closed(side) && (channel != medium
              || !retrieve() && !module.is(Ducts.DISTRIBUTOR.get()) && !paused());
    }

    boolean output(Direction side, Cargo cargo) {
        return accepts(side, cargo) && (side != face || cargo.channel() != medium || !servo());
    }

    /** The ejector may retry on the next tick when this inlet has spent its allowance. */
    public boolean itemInletRateLimited(Direction side) {
        return level != null && !level.isClientSide && !isRemoved() && exposes(Medium.ITEM, side)
              && source(side, Medium.ITEM) && available(side, Medium.ITEM) == 0;
    }

    boolean cryo() {
        return getBlockState().is(Ducts.CRYO.get());
    }

    private int baseRate(Medium channel) {
        return channel == Medium.ENERGY && cryo()
              ? dev.mekenthalpy.config.DuctServerConfig.cryoRate() : channel.rate;
    }

    private int rate(Direction side, Medium channel) {
        int base = baseRate(channel);
        if (channel == Medium.ENERGY && cryo() && !DuctNetwork.of(this, channel).cryoOnly) base = Medium.ENERGY.rate;
        if (closed(side)) return 0;
        if (side != face || channel != medium) return base;
        if (module.is(Ducts.SERVO.get())) return base / 8;
        if (retrieve()) return base / 2;
        return module.is(Ducts.REGULATOR.get()) ? base >> (step * 2) : base;
    }

    private int available(Direction side, Medium channel) {
        long tick = level.getGameTime();
        if (tick != budgetTick) {
            budgetTick = tick;
            java.util.Arrays.fill(used, 0);
        }
        return Math.max(0, rate(side, channel) - used[channel.ordinal() * 6 + side.ordinal()]);
    }

    private void charge(Direction side, Medium channel, int amount) {
        used[channel.ordinal() * 6 + side.ordinal()] += amount;
    }

    private int receive(Direction side, Cargo input, boolean simulate) {
        if (level == null || level.isClientSide || isRemoved() || MOVING.get() || input.count <= 0
              || !carries(input.channel()) || !source(side, input.channel()) || !accepts(side, input)) return 0;
        int limit = Math.min(input.count, available(side, input.channel()));
        if (limit <= 0) return 0;
        MOVING.set(true);
        try {
            int sent = DuctNetwork.of(this, input.channel()).route(worldPosition.relative(side), input.limit(limit), simulate);
            if (!simulate) charge(side, input.channel(), sent);
            return sent;
        } finally {
            MOVING.set(false);
        }
    }

    // Step zero is the legacy unrestricted retriever. Other steps target the
    // exposed stock per exact variant, including any item/fluid components.
    private static final int[] ITEM_STOCK = {0, 1, 8, 16, 32, 64, 256};
    private static final int[] FLUID_STOCK = {0, 250, 1000, 2000, 4000, 8000, 16000};
    private static final int[] ENERGY_STOCK = {0, 1000, 4000, 16000, 64000, 256000, 1024000};

    public static int stockTarget(Medium medium, int step) {
        int index = Math.clamp(step, 0, 6);
        return switch (medium) {
            case ITEM -> ITEM_STOCK[index];
            case FLUID -> FLUID_STOCK[index];
            case ENERGY -> ENERGY_STOCK[index];
        };
    }

    private Component targetDisplay() {
        return switch (medium) {
            case ITEM -> Component.literal(Integer.toString(ITEM_STOCK[step]));
            case FLUID -> Component.literal(FLUID_STOCK[step] + " mB");
            case ENERGY -> EnergyDisplay.of(ENERGY_STOCK[step]).getTextComponent();
        };
    }

    // Recheck on every simulated and actual insertion. Two retrievers serving the
    // same inventory in one tick must see deliveries made by the other.
    private int deficit(Object sink, Cargo cargo) {
        if (medium == Medium.ITEM && sink instanceof IItemHandler items) {
            int left = ITEM_STOCK[step];
            for (int i = 0, slots = items.getSlots(); i < slots && left > 0; i++) {
                var stack = items.getStackInSlot(i);
                if (ItemStack.isSameItemSameComponents(stack, cargo.item)) left -= stack.getCount();
            }
            return Math.max(0, left);
        }
        if (medium == Medium.FLUID && sink instanceof IFluidHandler fluids) {
            int left = FLUID_STOCK[step];
            for (int i = 0; i < fluids.getTanks() && left > 0; i++) {
                var stack = fluids.getFluidInTank(i);
                if (FluidStack.isSameFluidSameComponents(stack, cargo.fluid)) left -= stack.getAmount();
            }
            return Math.max(0, left);
        }
        if (medium == Medium.ENERGY && sink instanceof IStrictEnergyHandler power) {
            long left = ENERGY_STOCK[step];
            for (int i = 0; i < power.getEnergyContainerCount() && left > 0; i++) left -= power.getEnergy(i);
            return (int) Math.max(0L, left);
        }
        return 0;
    }

    int send(Port destination, Cargo cargo, boolean simulate) {
        Direction side = destination.side();
        Medium channel = destination.channel();
        if (channel != cargo.channel()) return 0;
        int n = Math.min(cargo.count, available(side, channel));
        if (n <= 0) return 0;
        var sink = destination.handler();
        if (face == side && channel == medium && retrieve() && step != 0) {
            n = Math.min(n, deficit(sink, cargo));
            if (n == 0) return 0;
        }
        int sent = 0;
        if (sink instanceof IItemHandler items && channel == Medium.ITEM) {
            sent = n - ItemHandlerHelper.insertItemStacked(items, cargo.item.copyWithCount(n), simulate).getCount();
        } else if (sink instanceof IFluidHandler fluids && channel == Medium.FLUID) {
            sent = fluids.fill(cargo.fluid.copyWithAmount(n), simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE);
        } else if (sink instanceof IStrictEnergyHandler power && channel == Medium.ENERGY) {
            sent = n - (int) power.insertEnergy(n, simulate ? Action.SIMULATE : Action.EXECUTE);
        }
        sent = Math.clamp(sent, 0, n);
        if (!simulate) charge(side, channel, sent);
        return sent;
    }

    boolean pump() {
        if (!servo() && !retrieve() && pending == null) return false;
        if (paused() || MOVING.get()) return true;
        MOVING.set(true);
        try {
            var local = new Port(this, face, worldPosition.relative(face), medium);
            Port destination = retrieve() ? local : null;
            if (pending != null) {
                flush(destination);
            } else if (available(face, medium) > 0) {
                if (retrieve()) DuctNetwork.of(this).retrieve(this, local, available(face, medium));
                else pull(local, null, available(face, medium));
            }
        } finally {
            MOVING.set(false);
        }
        return true;
    }

    private int deliver(Port destination, BlockPos source, Cargo cargo, boolean simulate) {
        if (destination == null) return DuctNetwork.of(this).route(source, cargo, simulate);
        return !source.equals(destination.pos()) && output(face, cargo) ? send(destination, cargo, simulate) : 0;
    }

    private void flush(Port destination) {
        int sent = deliver(destination, origin, pending, false);
        if (sent > 0) {
            pending = pending.remainder(sent);
            setChanged();
        }
    }

    boolean pull(Port source, Port destination, int limit) {
        int amount = Math.min(limit, source.node().available(source.side(), medium));
        if (amount <= 0) return false;
        Object inventory = source.handler();
        if (inventory == null) return false;
        int slots = inventory instanceof IItemHandler items ? items.getSlots()
              : inventory instanceof IFluidHandler fluids ? fluids.getTanks() : 1;
        // Rotate over large storage handlers instead of rescanning their entire contents every tick.
        for (int i = 0; i < Math.min(32, slots); i++) {
            int index = Math.floorMod(slotCursor + i, slots);
            Cargo offer = extract(inventory, index, amount, null);
            if (offer == null || !source.node().accepts(source.side(), offer)) continue;
            int room = deliver(destination, source.pos(), offer, true);
            if (room == 0) continue;
            Cargo taken = extract(inventory, index, room, offer);
            if (taken == null) continue;
            slotCursor = (index + 1) % slots;
            source.node().charge(source.side(), medium, taken.count);
            // Keep any remainder if the sink changed between simulation and execution.
            origin = source.pos();
            pending = taken;
            setChanged();
            flush(destination);
            return true;
        }
        if (slots > 32) slotCursor = (slotCursor + 32) % slots;
        return false;
    }

    private Cargo extract(Object inventory, int index, int limit, Cargo expected) {
        boolean simulate = expected == null;
        if (medium == Medium.ITEM && inventory instanceof IItemHandler items) {
            ItemStack stack = items.extractItem(index, limit, simulate);
            return stack.isEmpty() ? null : new Cargo(stack, FluidStack.EMPTY, stack.getCount());
        }
        if (medium == Medium.FLUID && inventory instanceof IFluidHandler fluids) {
            FluidStack sample = simulate ? fluids.getFluidInTank(index) : expected.fluid;
            if (sample.isEmpty()) return null;
            var stack = fluids.drain(sample.copyWithAmount(limit), simulate ? FluidAction.SIMULATE : FluidAction.EXECUTE);
            return stack.isEmpty() ? null : new Cargo(ItemStack.EMPTY, stack, stack.getAmount());
        }
        if (medium == Medium.ENERGY && inventory instanceof IStrictEnergyHandler power) {
            int n = (int) power.extractEnergy(limit, simulate ? Action.SIMULATE : Action.EXECUTE);
            if (n > 0) return new Cargo(ItemStack.EMPTY, FluidStack.EMPTY, n);
        }
        return null;
    }

    IItemHandler itemPort(Direction side) {
        return new IItemHandler() {
            public int getSlots() { return 1; }
            public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
            public int getSlotLimit(int slot) { return medium.rate; }
            public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0 && source(side, medium) && accepts(side, new Cargo(stack, FluidStack.EMPTY, stack.getCount()));
            }
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (slot != 0 || stack.isEmpty()) return stack;
                int n = receive(side, new Cargo(stack, FluidStack.EMPTY, stack.getCount()), simulate);
                return n == 0 ? stack : stack.copyWithCount(stack.getCount() - n);
            }
        };
    }

    IFluidHandler fluidPort(Direction side) {
        return new IFluidHandler() {
            public int getTanks() { return 1; }
            public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
            public int getTankCapacity(int tank) { return medium.rate; }
            public boolean isFluidValid(int tank, FluidStack stack) {
                return tank == 0 && source(side, medium) && accepts(side, new Cargo(ItemStack.EMPTY, stack, stack.getAmount()));
            }
            public int fill(FluidStack stack, FluidAction action) {
                return stack.isEmpty() ? 0 : receive(side, new Cargo(ItemStack.EMPTY, stack, stack.getAmount()), action.simulate());
            }
            public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
            public FluidStack drain(int max, FluidAction action) { return FluidStack.EMPTY; }
        };
    }

    IStrictEnergyHandler energyPort(Direction side) {
        return new IStrictEnergyHandler() {
            public int getEnergyContainerCount() { return 1; }
            public long getEnergy(int container) { return 0; }
            public long getMaxEnergy(int container) { return baseRate(Medium.ENERGY); }
            public long getNeededEnergy(int container) { return baseRate(Medium.ENERGY); }
            public void setEnergy(int container, long energy) {}
            public long insertEnergy(int container, long amount, Action action) {
                if (amount <= 0 || container != 0) return amount;
                return amount - receive(side, new Cargo(ItemStack.EMPTY, FluidStack.EMPTY, (int) Math.min(amount, baseRate(Medium.ENERGY))), action.simulate());
            }
            public long extractEnergy(int container, long amount, Action action) { return 0; }
        };
    }

    private CompoundTag snapshot(HolderLookup.Provider registries) {
        CompoundTag data = new CompoundTag();
        if (hasCovers()) data.put("covers", coverData(registries));
        if (face == null) return data;
        data.putInt("face", face.ordinal());
        if (!module.isEmpty()) data.put("module", module.save(registries));
        if (!filter.isEmpty()) data.put("filter", filter.save(registries));
        data.putInt("step", step);
        if (pending != null) {
            data.putLong("source", origin.asLong());
            if (medium == Medium.ITEM) data.put("item", pending.item.copyWithCount(pending.count).save(registries));
            if (medium == Medium.FLUID) data.put("fluid", pending.fluid.copyWithAmount(pending.count).save(registries));
            if (medium == Medium.ENERGY) data.putInt("joules", pending.count);
        }
        return data;
    }

    private void restore(CompoundTag data, HolderLookup.Provider registries) {
        loadCovers(data.getCompound("covers"), registries);
        ItemStack part = ItemStack.parseOptional(registries, data.getCompound("module"));
        ItemStack card = ItemStack.parseOptional(registries, data.getCompound("filter"));
        module = supports(part) && !(part.getItem() instanceof IngressFilterItem) ? part.copyWithCount(1) : ItemStack.EMPTY;
        filter = supports(card) && card.getItem() instanceof IngressFilterItem ? card.copyWithCount(1) : ItemStack.EMPTY;
        face = module.isEmpty() && filter.isEmpty() ? null : Direction.from3DDataValue(Math.clamp(data.getInt("face"), 0, 5));
        step = Math.clamp(data.getInt("step"), 0, retrieve() ? 6 : module.is(Ducts.DISTRIBUTOR.get()) ? 1 : 3);
        pending = null;
        if (servo() || retrieve()) {
            origin = BlockPos.of(data.getLong("source"));
            ItemStack item = ItemStack.parseOptional(registries, data.getCompound("item"));
            FluidStack fluid = FluidStack.parseOptional(registries, data.getCompound("fluid"));
            int n = switch (medium) {
                case ITEM -> item.getCount();
                case FLUID -> fluid.getAmount();
                case ENERGY -> data.getInt("joules");
            };
            if (n > 0) pending = new Cargo(item, fluid, n);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (face != null || hasCovers()) tag.put("duct", snapshot(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag.getCompound("duct"), registries);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if ((face != null || hasCovers()) && level != null) builder.set(Ducts.CONTENTS.get(), CustomData.of(snapshot(level.registryAccess())));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(Ducts.CONTENTS.get());
        if (data != null && level != null) {
            restore(data.copyTag(), level.registryAccess());
            if (!level.isClientSide) {
                changedPort();
                coversChanged();
            }
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("duct");
    }
}
