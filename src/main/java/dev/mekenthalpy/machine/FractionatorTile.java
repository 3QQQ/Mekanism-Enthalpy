package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.FractionatingRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.upgrade.IUpgradeData;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FractionatorTile extends ExperienceProducerTile
        implements MachineUpgrades.ByproductOverflowHost, MachineUpgrades.ByproductEnrichmentHost {
    private static final int CAPACITY = FractionatingRecipe.TANK_CAPACITY;
    private static final int CERTAIN = 10_000;
    private static final String LINES = "mekenthalpy_fractionation_lines";

    // The native tile creates these through virtual container factories in its constructor.
    private List<Line> lines;
    private List<IExtendedFluidTank> ports;
    private List<FactoryFluidContainerSlot> containers;
    private AugmentableMachineEnergy<FractionatorTile> energy;
    private EnergyInventorySlot chargeSlot;
    private final MachineRecipeIndex<FractionatingRecipe.Input, FractionatingRecipe> recipes =
            new MachineRecipeIndex<>(FractionatingRecipe.TYPE, FractionatingRecipe.PROCESSING_SIGNATURE);
    private int firstLine;
    private long energyUsed;
    private boolean restoreReservations;

    public FractionatorTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        ConfigInfo fluid = configComponent.getConfig(TransmissionType.FLUID);
        fluid.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, fluidPort(0)));
        fluid.addSlotInfo(DataType.OUTPUT_1, new FluidSlotInfo(false, true, fluidPort(1)));
        fluid.addSlotInfo(DataType.OUTPUT_2, new FluidSlotInfo(false, true, fluidPort(2)));
        fluid.addSlotInfo(DataType.OUTPUT, new FluidSlotInfo(false, true, fluidPort(1), fluidPort(2)));
        MachinePortRoles.fluids(fluid);
        fluid.setDataType(DataType.INPUT, RelativeSide.BACK);
        fluid.setDataType(DataType.OUTPUT_1, RelativeSide.LEFT);
        fluid.setDataType(DataType.OUTPUT_2, RelativeSide.RIGHT);
        ConfigInfo items = configComponent.getConfig(TransmissionType.ITEM);
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, chargeSlot));
        // Saved item input faces still point to the same charging slot.
        items.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, chargeSlot));
        items.setDataType(DataType.ENERGY, RelativeSide.BOTTOM);
        items.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, lines.stream().<IInventorySlot>map(line -> line.output).toList()));
        MachinePortRoles.items(items);
        items.setDataType(DataType.OUTPUT, RelativeSide.FRONT);
        setupEnergyInput(energy);
        ejectorComponent = new TileComponentEjector(this);
        ejectorComponent.setOutputData(configComponent, TransmissionType.FLUID);
        ejectorComponent.setOutputData(configComponent, TransmissionType.ITEM);
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        FluidTankHelper holder = FluidTankHelper.forSideWithConfig(this);
        int count = factoryLines(((FractionatorBlocks.FractionatorBlock) getBlockHolder().value()).variant().lines());
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            allocated.add(new Line(holder.addTank(AugmentableFluidTank.input(this, CAPACITY, this::acceptsFeed, listener)),
                    holder.addTank(AugmentableFluidTank.output(this, CAPACITY, listener)),
                    holder.addTank(AugmentableFluidTank.output(this, CAPACITY, listener))));
        }
        lines = List.copyOf(allocated);
        var shared = new ArrayList<IExtendedFluidTank>(3);
        for (int port = 0; port < 3; port++) {
            int role = port;
            shared.add(count == 1 ? tank(0, role) : new FactoryFluidTank(lines.stream().map(line -> line.tank(role)).toList()));
        }
        ports = List.copyOf(shared);
        return holder.build();
    }

    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        EnergyContainerHelper holder = EnergyContainerHelper.forSideWithConfig(this);
        energy = new AugmentableMachineEnergy<>(this, listener);
        holder.addContainer(energy);
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        InventorySlotHelper holder = InventorySlotHelper.forSideWithConfig(this);
        int count = factoryLines(((FractionatorBlocks.FractionatorBlock) getBlockHolder().value()).variant().lines());
        boolean factory = count > 1;
        chargeSlot = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener, factory ? FactoryGridLayout.FLUID_POWER_X : 134,
                factory ? FactoryGridLayout.FLUID_POWER_Y : SingleMachineLayout.PAIR_BOTTOM_Y);
        holder.addSlot(chargeSlot);
        for (int line = 0; line < count; line++) {
            lines.get(line).output = OutputInventorySlot.at(listener, factory ? FactoryGridLayout.FLUID_ONLY.laneX(line, count) : 134,
                    factory ? FactoryGridLayout.FLUID_BUCKET_Y : SingleMachineLayout.PAIR_TOP_Y);
        }
        holder.addSlot(lines.getFirst().output);
        var buckets = new ArrayList<FactoryFluidContainerSlot>(ports.size());
        if (factory) {
            for (int port = 0; port < ports.size(); port++) {
                var bucket = new FactoryFluidContainerSlot(fluidPort(port), port == 0, listener,
                        FactoryGridLayout.FLUID_ONLY.tankX(port, count) + 1, FactoryGridLayout.FLUID_BUCKET_Y);
                holder.addSlot(bucket);
                buckets.add(bucket);
            }
        }
        containers = List.copyOf(buckets);
        // Old factories saved the common residue in slot 1, followed by the three bucket slots.
        for (int line = 1; line < count; line++) {
            holder.addSlot(lines.get(line).output);
        }
        return holder.build();
    }

    public int lineCount() {
        return lines.size();
    }

    public IExtendedFluidTank tank(int line, int port) {
        return lines.get(line).tank(port);
    }

    public IExtendedFluidTank fluidPort(int port) {
        return ports.get(port);
    }

    public AugmentableMachineEnergy<FractionatorTile> energy() {
        return energy;
    }

    public long energyUsed() {
        return energyUsed;
    }

    public int progress(int line) {
        return lines.get(line).progress;
    }

    public double scaledProgress(int line) {
        Line state = lines.get(line);
        return state.duration == 0 ? 0 : Math.min(1, (double) state.progress / state.duration);
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        chargeSlot.fillContainerOrConvert();
        var indexed = recipes.entries((ServerLevel) getLevel());
        if (restoreReservations) {
            restoreLegacyReservations(indexed);
            restoreReservations = false;
        }
        containers.forEach(FactoryFluidContainerSlot::transferContainer);
        energyUsed = 0;
        processWithCooling(this::processWork, () -> energyUsed);
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private void processWork() {
        var indexed = recipes.entries((ServerLevel) getLevel());
        boolean enabled = canFunction();
        var stats = MachineUpgrades.stats(this);
        for (int offset = 0; offset < lines.size(); offset++) {
            Line line = lines.get((firstLine + offset) % lines.size());
            long paid = ProcessingRounds.process(this, rounds -> tickLine(line, indexed, enabled, stats, rounds));
            energyUsed += paid;
        }
        firstLine = (firstLine + 1) % lines.size();
    }

    private long tickLine(Line line, List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed, boolean enabled,
                          MachineUpgrades.Stats stats, ProcessingRounds rounds) {
        var match = findRecipe(line, indexed);
        if (match == null) {
            line.duration = 0;
            return 0;
        }

        FractionatingRecipe recipe = match.holder().value();
        boolean starting = line.recipe == null;
        FluidStack feed = starting ? fluidPort(0).getFluid() : line.reservedFeed;
        line.duration = stats.processingTicks(MekanismUtils.getTicks(this, recipe.ticks()));
        if (!rounds.permits(this, stats, match.holder().id(), recipe.ticks(), line.duration, line.progress)) {
            return 0;
        }
        int enrichmentEnergy = starting ? stats.enrichmentEnergyMultiplier() : line.enrichmentEnergyMultiplier;
        long cost = stats.processingEnergyPerTick(this, recipe.ticks(), MekanismUtils.getEnergyPerTick(this, recipe.energyPerTick()), enrichmentEnergy);
        int extra = starting ? (recipe.refluxAmount() > 0 && MachineUpgrades.reflux(this, stats)
              ? recipe.refluxAmount() : 0) : Math.min(line.reflux, recipe.feed().amount() - recipe.light().getAmount());
        if (extra > 0) {
            long surcharge = Math.ceilDiv(cost, 2L);
            if (cost > Long.MAX_VALUE - surcharge) return 0;
            cost += surcharge;
        }
        var light = recipe.lightFraction(extra);
        var heavy = recipe.heavyFraction(extra);
        int earned = line.progress + 1 >= line.duration ? recipe.experienceHundredths() : 0;
        var byproduct = recipe.residue().orElse(null);
        int chance = byproduct == null ? 0 : stats.enrichmentChance().apply(byproduct.chance());
        ItemStack residue = starting && chance > 0 ? byproduct.result() : line.residue;
        if (!enabled || !fluidPort(1).insert(light, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || !heavy.isEmpty() && !fluidPort(2).insert(heavy, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || !stats.byproductOverflow() && !line.output.insertItem(residue, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
            return 0;
        }

        energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (starting) {
            line.recipe = match.holder().id();
            line.signature = match.signature();
            line.reservedFeed = feed.copyWithAmount(recipe.feed().amount());
            line.reflux = extra;
            line.enrichmentEnergyMultiplier = enrichmentEnergy;
            line.residue = chance > 0 && getLevel().getRandom().nextInt(CERTAIN) < chance ? residue.copy() : ItemStack.EMPTY;
        }

        if (++line.progress >= line.duration) {
            if (fluidPort(0) instanceof FactoryFluidTank shared) {
                shared.extractMatching(line.reservedFeed, recipe.feed().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            } else {
                fluidPort(0).extract(recipe.feed().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            }
            fluidPort(1).insert(light, Action.EXECUTE, AutomationType.INTERNAL);
            if (!heavy.isEmpty()) {
                fluidPort(2).insert(heavy, Action.EXECUTE, AutomationType.INTERNAL);
            }
            if (!line.residue.isEmpty()) {
                line.output.insertItem(line.residue, Action.EXECUTE, AutomationType.INTERNAL);
            }
            storeExperienceHundredths(earned);
            line.clear();
        }
        markForSave();
        return cost;
    }

    private MachineRecipeIndex.Entry<FractionatingRecipe> findRecipe(Line line, List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed) {
        if (line.recipe != null) {
            var paid = paidRecipe(line, indexed);
            if (paid != null && paid.holder().value().feed().test(line.reservedFeed)
                    && feedAmount(line.reservedFeed) >= paid.holder().value().feed().amount()) {
                return paid;
            }
            line.clear();
            markForSave();
        }

        FluidStack feed = fluidPort(0).getFluid();
        int available = feed.getAmount();
        for (Line other : lines) {
            if (!other.reservedFeed.isEmpty() && FluidStack.isSameFluidSameComponents(feed, other.reservedFeed)) {
                available = Math.max(0, available - other.reservedFeed.getAmount());
            }
        }
        FluidStack unreserved = feed.copyWithAmount(available);
        if (unreserved.isEmpty()) {
            return null;
        }
        for (var candidate : indexed) {
            if (candidate.holder().value().feed().test(unreserved)) {
                return candidate;
            }
        }
        return null;
    }

    private int feedAmount(FluidStack stack) {
        IExtendedFluidTank feed = fluidPort(0);
        return feed instanceof FactoryFluidTank shared ? shared.amountOf(stack) : feed.isFluidEqual(stack) ? feed.getFluidAmount() : 0;
    }

    private static MachineRecipeIndex.Entry<FractionatingRecipe> paidRecipe(Line line, List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed) {
        for (var candidate : indexed) {
            if (candidate.holder().id().equals(line.recipe) && candidate.signature().equals(line.signature)) {
                return candidate;
            }
        }
        return null;
    }

    private void restoreLegacyReservations(List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed) {
        for (Line line : lines) {
            if (line.recipe != null && line.reservedFeed.isEmpty()) {
                var paid = paidRecipe(line, indexed);
                FluidStack stored = line.feed.getFluid();
                if (paid != null && paid.holder().value().feed().test(stored)) {
                    line.reservedFeed = stored.copyWithAmount(paid.holder().value().feed().amount());
                    markForSave();
                }
            }
        }
    }

    private boolean acceptsFeed(FluidStack stack) {
        return !(getLevel() instanceof ServerLevel level) || recipes.entries(level).stream()
                .anyMatch(recipe -> recipe.holder().value().feed().ingredient().test(stack));
    }

    @Override
    public FluidStack insertFluid(FluidStack stack, Direction side, Action action) {
        IExtendedFluidTank feed = fluidPort(0);
        return side == null || getFluidTanks(side).contains(feed) ? feed.insert(stack, action, AutomationType.handler(side)) : stack;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableLong.create(this::energyUsed, value -> energyUsed = value));
        for (Line line : lines) {
            menu.track(SyncableInt.create(() -> line.progress, value -> line.progress = value));
            menu.track(SyncableInt.create(() -> line.duration, value -> line.duration = value));
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag saved = new ListTag();
        for (Line line : lines) {
            CompoundTag entry = new CompoundTag();
            if (line.recipe != null) {
                entry.putInt("ticks", line.progress);
                if (line.reflux > 0) entry.putInt("reflux", line.reflux);
                entry.putString("recipe", line.recipe.toString());
                entry.putString("signature", line.signature);
                if (line.enrichmentEnergyMultiplier != MachineUpgrades.MAX_CHANCE) {
                    entry.putInt("enrichment_energy", line.enrichmentEnergyMultiplier);
                }
                if (!line.reservedFeed.isEmpty()) {
                    entry.put("feed", line.reservedFeed.save(registries));
                }
                if (!line.residue.isEmpty()) {
                    entry.put("residue", line.residue.save(registries));
                }
            }
            saved.add(entry);
        }
        tag.put(LINES, saved);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restoreReservations = false;
        ListTag saved = tag.getList(LINES, Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            line.clear();
            if (i < saved.size()) {
                CompoundTag entry = saved.getCompound(i);
                line.signature = entry.getString("signature");
                line.recipe = line.signature.isEmpty() ? null : ResourceLocation.tryParse(entry.getString("recipe"));
                if (line.recipe != null) {
                    line.reflux = Math.clamp(entry.getInt("reflux"), 0, CAPACITY);
                line.progress = Math.clamp(entry.getInt("ticks"), 0, 72_000);
                    line.enrichmentEnergyMultiplier = Math.clamp(entry.getInt("enrichment_energy"), MachineUpgrades.MAX_CHANCE,
                            MachineUpgrades.MAX_ENRICHMENT_ENERGY_MULTIPLIER);
                    line.reservedFeed = FluidStack.parseOptional(registries, entry.getCompound("feed"));
                    restoreReservations |= line.reservedFeed.isEmpty();
                    line.residue = ItemStack.parseOptional(registries, entry.getCompound("residue"));
                }
            }
        }
    }

    @Override
    public IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        return new UpgradeData(saveWithoutMetadata(registries));
    }

    @Override
    public void parseUpgradeData(HolderLookup.Provider registries, IUpgradeData data) {
        if (data instanceof UpgradeData snapshot) {
            loadWithComponents(snapshot.state, registries);
        } else {
            super.parseUpgradeData(registries, data);
        }
    }

    private record UpgradeData(CompoundTag state) implements IUpgradeData {
    }

    @Override
    public void applyInventorySlots(BlockEntity.DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        int carried = attached.containers().size();
        if (lineCount() > 1 && (carried == 2 || carried == 2 + containers.size())) {
            slots = slots.subList(0, carried);
        }
        super.applyInventorySlots(input, slots, attached);
    }

    private static final class Line {
        private final IExtendedFluidTank feed;
        private final IExtendedFluidTank light;
        private final IExtendedFluidTank heavy;
        private OutputInventorySlot output;
        private ResourceLocation recipe;
        private String signature = "";
        private int progress;
        private int duration;
        private int reflux;
        private int enrichmentEnergyMultiplier = MachineUpgrades.MAX_CHANCE;
        private FluidStack reservedFeed = FluidStack.EMPTY;
        private ItemStack residue = ItemStack.EMPTY;

        private Line(IExtendedFluidTank feed, IExtendedFluidTank light, IExtendedFluidTank heavy) {
            this.feed = feed;
            this.light = light;
            this.heavy = heavy;
        }

        private IExtendedFluidTank tank(int port) {
            return switch (port) {
                case 0 -> feed;
                case 1 -> light;
                case 2 -> heavy;
                default -> throw new IndexOutOfBoundsException(port);
            };
        }

        private void clear() {
            recipe = null;
            signature = "";
            progress = 0;
            reflux = 0;
            enrichmentEnergyMultiplier = MachineUpgrades.MAX_CHANCE;
            reservedFeed = FluidStack.EMPTY;
            residue = ItemStack.EMPTY;
        }
    }
}
