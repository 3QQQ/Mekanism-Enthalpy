package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.FractionatingRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FractionatorTile extends ExperienceProducerTile
        implements MachineUpgrades.ByproductOverflowHost, MachineUpgrades.ByproductEnrichmentHost {
    private static final int CAPACITY = FractionatingRecipe.TANK_CAPACITY;
    private static final int CERTAIN = 10_000;
    private static final String LINES = "mekenthalpy_fractionation_lines";

    // The native tile creates these through virtual container factories in its constructor.
    private List<Line> lines;
    private AugmentableMachineEnergy<FractionatorTile> energy;
    private EnergyInventorySlot chargeSlot;
    private OutputInventorySlot residueSlot;
    private final MachineRecipeIndex<FractionatingRecipe.Input, FractionatingRecipe> recipes =
            new MachineRecipeIndex<>(FractionatingRecipe.TYPE, FractionatingRecipe.PROCESSING_SIGNATURE);
    private int firstLine;
    private long energyUsed;

    public FractionatorTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        ConfigInfo fluid = configComponent.getConfig(TransmissionType.FLUID);
        fluid.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, lines.stream().map(Line::feed).toList()));
        fluid.addSlotInfo(DataType.OUTPUT_1, new FluidSlotInfo(false, true, lines.stream().map(Line::light).toList()));
        fluid.addSlotInfo(DataType.OUTPUT_2, new FluidSlotInfo(false, true, lines.stream().map(Line::heavy).toList()));
        fluid.setDataType(DataType.INPUT, RelativeSide.BACK);
        fluid.setDataType(DataType.OUTPUT_1, RelativeSide.LEFT);
        fluid.setDataType(DataType.OUTPUT_2, RelativeSide.RIGHT);
        ConfigInfo items = configComponent.setupInputConfig(TransmissionType.ITEM, chargeSlot);
        items.setDataType(DataType.INPUT, RelativeSide.BOTTOM);
        items.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, residueSlot));
        MachinePortRoles.items(items);
        items.setDataType(DataType.OUTPUT, RelativeSide.FRONT);
        ConfigInfo power = configComponent.setupInputConfig(TransmissionType.ENERGY, energy);
        power.setDataType(DataType.INPUT, RelativeSide.TOP);
        power.setDataType(DataType.INPUT, RelativeSide.BOTTOM);
        ejectorComponent = new TileComponentEjector(this);
        ejectorComponent.setOutputData(configComponent, TransmissionType.FLUID);
        ejectorComponent.setOutputData(configComponent, TransmissionType.ITEM);
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        FluidTankHelper holder = FluidTankHelper.forSideWithConfig(this);
        int count = ((FractionatorBlocks.FractionatorBlock) getBlockHolder().value()).variant().lines();
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            allocated.add(new Line(holder.addTank(AugmentableFluidTank.input(this, CAPACITY, this::acceptsFeed, listener)),
                    holder.addTank(AugmentableFluidTank.output(this, CAPACITY, listener)),
                    holder.addTank(AugmentableFluidTank.output(this, CAPACITY, listener))));
        }
        lines = List.copyOf(allocated);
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
        int count = ((FractionatorBlocks.FractionatorBlock) getBlockHolder().value()).variant().lines();
        boolean factory = count > 1;
        chargeSlot = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener, factory ? FactoryGridLayout.POWER_SLOT_X : 151,
                factory ? FactoryGridLayout.PRIMARY_INPUT_Y : 120);
        holder.addSlot(chargeSlot);
        residueSlot = OutputInventorySlot.at(listener, factory ? FactoryGridLayout.POWER_SLOT_X : 116,
                factory ? 45 + FactoryGridLayout.HEADER_INSET : 47);
        holder.addSlot(residueSlot);
        return holder.build();
    }

    public int lineCount() {
        return lines.size();
    }

    public IExtendedFluidTank tank(int line, int port) {
        return switch (port) {
            case 0 -> lines.get(line).feed;
            case 1 -> lines.get(line).light;
            case 2 -> lines.get(line).heavy;
            default -> throw new IndexOutOfBoundsException(port);
        };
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
        energyUsed = 0;
        boolean enabled = canFunction();
        var stats = MachineUpgrades.stats(this);
        for (int offset = 0; offset < lines.size(); offset++) {
            Line line = lines.get((firstLine + offset) % lines.size());
            long paid = ProcessingRounds.process(rounds -> tickLine(line, indexed, enabled, stats, rounds));
            energyUsed += paid;
        }
        firstLine = (firstLine + 1) % lines.size();
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private long tickLine(Line line, List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed, boolean enabled,
                          MachineUpgrades.Stats stats, ProcessingRounds rounds) {
        var match = findRecipe(line, indexed);
        if (match == null) {
            if (line.recipe != null) {
                line.clear();
                markForSave();
            }
            line.duration = 0;
            return 0;
        }

        FractionatingRecipe recipe = match.holder().value();
        if (line.recipe != null && (!match.holder().id().equals(line.recipe) || !match.signature().equals(line.signature))) {
            line.clear();
            markForSave();
        }
        line.duration = stats.processingTicks(MekanismUtils.getTicks(this, recipe.ticks()));
        if (!rounds.permits(this, stats, match.holder().id(), recipe.ticks(), line.duration, line.progress)) {
            return 0;
        }
        long cost = stats.processingEnergyPerTick(this, recipe.ticks(), MekanismUtils.getEnergyPerTick(this, recipe.energyPerTick()));
        int earned = line.progress + 1 >= line.duration ? recipe.experienceHundredths() : 0;
        var byproduct = recipe.residue().orElse(null);
        int chance = byproduct == null || byproduct.chance() == 0
                ? 0 : Math.min(CERTAIN, byproduct.chance() + stats.enrichmentChanceBonus());
        ItemStack residue = line.recipe != null ? line.residue : chance > 0 ? byproduct.result() : ItemStack.EMPTY;
        if (!enabled || !line.light.insert(recipe.light(), Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || !recipe.heavy().isEmpty() && !line.heavy.insert(recipe.heavy(), Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || !stats.byproductOverflow() && !residueSlot.insertItem(residue, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                || energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
            return 0;
        }

        energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (line.recipe == null) {
            line.recipe = match.holder().id();
            line.signature = match.signature();
            line.residue = chance > 0 && getLevel().getRandom().nextInt(CERTAIN) < chance ? residue.copy() : ItemStack.EMPTY;
        }

        if (++line.progress >= line.duration) {
            line.feed.extract(recipe.feed().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            line.light.insert(recipe.light(), Action.EXECUTE, AutomationType.INTERNAL);
            if (!recipe.heavy().isEmpty()) {
                line.heavy.insert(recipe.heavy(), Action.EXECUTE, AutomationType.INTERNAL);
            }
            if (!line.residue.isEmpty()) {
                residueSlot.insertItem(line.residue, Action.EXECUTE, AutomationType.INTERNAL);
            }
            storeExperienceHundredths(earned);
            line.clear();
        }
        markForSave();
        return cost;
    }

    private MachineRecipeIndex.Entry<FractionatingRecipe> findRecipe(Line line, List<MachineRecipeIndex.Entry<FractionatingRecipe>> indexed) {
        FluidStack feed = line.feed.getFluid();
        if (feed.isEmpty()) {
            return null;
        }
        MachineRecipeIndex.Entry<FractionatingRecipe> first = null;
        for (var candidate : indexed) {
            if (candidate.holder().value().feed().test(feed)) {
                if (candidate.holder().id().equals(line.recipe)) {
                    return candidate;
                }
                if (first == null) {
                    first = candidate;
                }
            }
        }
        return first;
    }

    private boolean acceptsFeed(FluidStack stack) {
        return !(getLevel() instanceof ServerLevel level) || batchSize(level, stack) > 0;
    }

    private int batchSize(ServerLevel level, FluidStack stack) {
        for (var recipe : recipes.entries(level)) {
            if (recipe.holder().value().feed().ingredient().test(stack)) {
                return recipe.holder().value().feed().amount();
            }
        }
        return 0;
    }

    @Override
    public FluidStack insertFluid(FluidStack stack, Direction side, Action action) {
        if (stack.isEmpty() || !(getLevel() instanceof ServerLevel level)) {
            return stack;
        }
        int batch = batchSize(level, stack);
        if (batch == 0) {
            return stack;
        }
        var exposed = getFluidTanks(side);
        var candidates = lines.stream().map(Line::feed).filter(exposed::contains)
                .sorted(Comparator.comparingInt(tank -> {
                    int stored = tank.getFluidAmount();
                    return stored > 0 && stored < batch ? -stored : stored;
                })).map(tank -> new BatchFluidIntake.Target(tank, batch)).toList();
        return BatchFluidIntake.insert(stack, candidates, action, AutomationType.handler(side));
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
                entry.putString("recipe", line.recipe.toString());
                entry.putString("signature", line.signature);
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
        ListTag saved = tag.getList(LINES, Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            line.clear();
            if (i < saved.size()) {
                CompoundTag entry = saved.getCompound(i);
                line.signature = entry.getString("signature");
                line.recipe = line.signature.isEmpty() ? null : ResourceLocation.tryParse(entry.getString("recipe"));
                if (line.recipe != null) {
                    line.progress = Math.clamp(entry.getInt("ticks"), 0, 72_000);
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

    private static final class Line {
        private final IExtendedFluidTank feed;
        private final IExtendedFluidTank light;
        private final IExtendedFluidTank heavy;
        private ResourceLocation recipe;
        private String signature = "";
        private int progress;
        private int duration;
        private ItemStack residue = ItemStack.EMPTY;

        private Line(IExtendedFluidTank feed, IExtendedFluidTank light, IExtendedFluidTank heavy) {
            this.feed = feed;
            this.light = light;
            this.heavy = heavy;
        }

        private IExtendedFluidTank feed() {
            return feed;
        }

        private IExtendedFluidTank light() {
            return light;
        }

        private IExtendedFluidTank heavy() {
            return heavy;
        }

        private void clear() {
            recipe = null;
            signature = "";
            progress = 0;
            residue = ItemStack.EMPTY;
        }
    }
}
