package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.WetSievingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.SerializationConstants;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.containers.fluid.AttachedFluids;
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
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.upgrade.IUpgradeData;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public final class WetSieveTile extends EnthalpyConfigurableTile
        implements MachineUpgrades.WashWaterRecoveryHost, MachineUpgrades.ByproductOverflowHost {
    private static final String WORK = "mekenthalpy_wet_sieving_work";
    private static final String FACTORY_WORK = "mekenthalpy_wet_sieving_lines";
    private static final String PENDING_LIQUID = "mekenthalpy_wet_sieving_pending_liquid";
    private final MachineRecipeIndex<WetSievingRecipe.Input, WetSievingRecipe> recipes =
            new MachineRecipeIndex<>(WetSievingRecipe.TYPE, WetSievingRecipe.CODEC.codec());

    private AugmentableMachineEnergy<WetSieveTile> energy;
    private IExtendedFluidTank liquid;
    // Mekanism builds the fluid holder before the item slots.
    private List<Line> lines;
    private final List<FluidStack> pendingLiquid = new ArrayList<>();
    private EnergyInventorySlot charger;
    private int firstLine;
    private long energyUsed;

    public WetSieveTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        items.addSlotInfo(DataType.OUTPUT_1, new InventorySlotInfo(false, true, lines.stream().<IInventorySlot>map(line -> line.fine).toList()));
        items.addSlotInfo(DataType.OUTPUT_2, new InventorySlotInfo(false, true, lines.stream().<IInventorySlot>map(line -> line.coarse).toList()));
        MachinePortRoles.groupedItems(items, lines.stream().<IInventorySlot>map(line -> line.input).toList());
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, charger));
        items.setDataType(DataType.INPUT, RelativeSide.LEFT);
        items.setDataType(DataType.OUTPUT_1, RelativeSide.FRONT);
        items.setDataType(DataType.OUTPUT_2, RelativeSide.RIGHT);
        items.setDataType(DataType.ENERGY, RelativeSide.BOTTOM);

        var fluids = configComponent.getConfig(TransmissionType.FLUID);
        fluids.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, liquid));
        fluids.setCanEject(false);
        fluids.setDataType(DataType.INPUT, RelativeSide.BACK);

        setupEnergyInput(energy);
        ejectorComponent = new TileComponentEjector(this);
        ejectorComponent.setOutputData(configComponent, TransmissionType.ITEM);
    }

    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        var holder = EnergyContainerHelper.forSideWithConfig(this);
        energy = new AugmentableMachineEnergy<>(this, listener);
        holder.addContainer(energy);
        return holder.build();
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        var holder = FluidTankHelper.forSideWithConfig(this);
        var block = (WetSieveBlocks.SieveBlock) getBlockHolder().value();
        int count = factoryLines(block.variant().lines());
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            allocated.add(new Line());
        }
        lines = List.copyOf(allocated);
        liquid = holder.addTank(AugmentableFluidTank.input(this, WetSievingRecipe.TANK_CAPACITY * count, this::acceptsLiquid, listener));
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        boolean factory = lineCount() > 1;
        var layout = FactoryGridLayout.SAWING;
        charger = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener,
                factory ? FactoryGridLayout.FLUID_POWER_X : SingleMachineLayout.RIGHT_X,
                factory ? FactoryGridLayout.FLUID_POWER_Y : SingleMachineLayout.MIDDLE_Y);
        for (int i = 0; i < lineCount(); i++) {
            var line = lines.get(i);
            int x = layout.laneX(i, lineCount());
            line.input = new SealableInputSlot(this::acceptsMaterial, listener, factory ? x : SingleMachineLayout.INPUT_X,
                    factory ? FactoryGridLayout.FLUID_INPUT_Y : SingleMachineLayout.MIDDLE_Y);
            line.fine = OutputInventorySlot.at(listener, factory ? x : SingleMachineLayout.OUTPUT_X,
                    factory ? layout.outputY() : SingleMachineLayout.PAIR_TOP_Y);
            line.coarse = OutputInventorySlot.at(listener, factory ? x : SingleMachineLayout.OUTPUT_X,
                    factory ? layout.secondaryOutputY() : SingleMachineLayout.PAIR_BOTTOM_Y);
            holder.addSlot(line.input);
            holder.addSlot(line.fine);
            holder.addSlot(line.coarse);
            if (i == 0) {
                // Keep the original machine's item slot indices and append each additional line.
                holder.addSlot(charger);
            }
        }
        return holder.build();
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        charger.fillContainerOrConvert();
        energyUsed = 0;
        processWithCooling(this::processWork, () -> energyUsed);
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private void processWork() {
        var indexed = recipes.entries((ServerLevel) getLevel());
        if (isSorting()) {
            FactoryInputSorting.single(lines.stream().filter(line -> line.progress == 0).map(line -> line.input).toList(),
                    stack -> indexed.stream().map(entry -> entry.holder().value()).filter(recipe -> recipe.input().ingredient().test(stack))
                            .mapToInt(recipe -> recipe.input().count()).min().orElse(0));
        }
        var stats = MachineUpgrades.stats(this);
        promotePendingLiquid();
        var match = selectRecipe(indexed, stats);
        if (match != null && canFunction() && !liquid.isEmpty() && match.holder().value().liquid().ingredient().test(liquid.getFluid())) {
            int rounds = lines.stream().anyMatch(line -> line.progress > 0) ? 1
                    : stats.processingOperations(this, match.holder().value().ticks());
            ProcessingRounds.shared(this, rounds, () -> energyUsed, () -> advance(match, stats));
        }
        firstLine = (firstLine + 1) % lineCount();
        promotePendingLiquid();
    }

    private MachineRecipeIndex.Entry<WetSievingRecipe> selectRecipe(
            List<MachineRecipeIndex.Entry<WetSievingRecipe>> indexed, MachineUpgrades.Stats stats) {
        MachineRecipeIndex.Entry<WetSievingRecipe> locked = null;
        for (var line : lines) {
            if (line.progress == 0) {
                line.duration = 0;
                continue;
            }
            var saved = indexed.stream().filter(candidate -> line.hasWorkFor(candidate)
                    && candidate.holder().value().input().test(line.input.recipeStack())).findFirst().orElse(null);
            if (saved == null) {
                line.clearWork();
                markForSave();
                continue;
            }
            line.duration = MachineUpgrades.stats(this).processingTicks(MekanismUtils.getTicks(this, saved.holder().value().ticks()));
            if (locked == null && acceptsStoredLiquid(saved.holder().value())) {
                locked = saved;
            }
        }
        if (locked != null) {
            return locked;
        }
        MachineRecipeIndex.Entry<WetSievingRecipe> waiting = null;
        for (var entry : indexed) {
            var recipe = entry.holder().value();
            if (!acceptsStoredLiquid(recipe)) {
                continue;
            }
            for (var line : lines) {
                if (line.progress == 0 && recipe.input().test(line.input.recipeStack())) {
                    if (liquid.getFluidAmount() >= liquidRequired(recipe, stats) && canOutput(line, recipe, stats.byproductOverflow())) {
                        return entry;
                    }
                    if (waiting == null) {
                        waiting = entry;
                    }
                }
            }
        }
        return waiting;
    }

    private boolean acceptsStoredLiquid(WetSievingRecipe recipe) {
        return liquid.isEmpty() || recipe.liquid().ingredient().test(liquid.getFluid());
    }

    private void advance(MachineRecipeIndex.Entry<WetSievingRecipe> match, MachineUpgrades.Stats stats) {
        var recipe = match.holder().value();
        int fluidNeeded = liquidRequired(recipe, stats);
        int duration = stats.processingTicks(MekanismUtils.getTicks(this, recipe.ticks()));
        long fee = stats.processingEnergyPerTick(this, recipe.ticks(), MekanismUtils.getEnergyPerTick(this, recipe.energyPerTick()));
        int paidMask = 0;
        for (int i = 0; i < lineCount(); i++) {
            if (lines.get(i).progress > 0) {
                paidMask |= 1 << i;
            }
        }
        // Budget only complete washes. Give resumable work first use of the common liquid.
        int budget = liquid.getFluidAmount();
        for (int pass = 0; pass < 2; pass++) {
            boolean resume = pass == 0;
            for (int offset = 0; offset < lineCount() && budget >= fluidNeeded; offset++) {
                int i = (firstLine + offset) % lineCount();
                var line = lines.get(i);
                boolean paid = (paidMask & (1 << i)) != 0;
                if (paid == resume && (!paid || line.hasWorkFor(match)) && recipe.input().test(line.input.recipeStack())
                        && canOutput(line, recipe, stats.byproductOverflow())
                        && energy.extract(fee, Action.SIMULATE, AutomationType.INTERNAL) == fee) {
                    budget -= fluidNeeded;
                    energy.extract(fee, Action.EXECUTE, AutomationType.INTERNAL);
                    energyUsed += fee;
                    line.activeRecipe = match.holder().id();
                    line.signature = match.signature();
                    line.duration = duration;
                    if (++line.progress >= duration) {
                        line.input.shrinkStack(recipe.input().count(), Action.EXECUTE);
                        liquid.extract(fluidNeeded, Action.EXECUTE, AutomationType.INTERNAL);
                        line.fine.insertItem(recipe.fine(), Action.EXECUTE, AutomationType.INTERNAL);
                        line.coarse.insertItem(recipe.coarse(), Action.EXECUTE, AutomationType.INTERNAL);
                        line.clearWork();
                    }
                    markForSave();
                }
            }
        }
    }

    private static int liquidRequired(WetSievingRecipe recipe, MachineUpgrades.Stats stats) {
        return stats.fluidInput(recipe.liquid().amount(), recipe.minimumLiquid());
    }

    private static boolean canOutput(Line line, WetSievingRecipe recipe, boolean overflow) {
        return line.fine.insertItem(recipe.fine(), Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                && (overflow || line.coarse.insertItem(recipe.coarse(), Action.SIMULATE, AutomationType.INTERNAL).isEmpty());
    }

    private boolean acceptsMaterial(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || recipes.entries(level).stream()
                .anyMatch(entry -> entry.holder().value().input().ingredient().test(stack));
    }

    private boolean acceptsLiquid(FluidStack stack) {
        return !(getLevel() instanceof ServerLevel level) || recipes.entries(level).stream()
                .anyMatch(entry -> entry.holder().value().liquid().ingredient().test(stack));
    }

    @Override
    public FluidStack insertFluid(FluidStack stack, Direction side, Action action) {
        if (!getFluidTanks(side).contains(liquid) || liquid.isEmpty() && !pendingLiquid.isEmpty()) {
            return stack;
        }
        return liquid.insert(stack, action, AutomationType.handler(side));
    }

    private void promotePendingLiquid() {
        if (liquid.isEmpty() && !pendingLiquid.isEmpty()) {
            restoreLiquid(pendingLiquid.removeFirst());
            markForSave();
        }
    }

    private void restoreLiquid(FluidStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        int added = 0;
        if (liquid.isEmpty() || FluidStack.isSameFluidSameComponents(liquid.getFluid(), stack)) {
            int stored = liquid.getFluidAmount();
            added = Math.min(stack.getAmount(), Math.max(0, liquid.getCapacity() - stored));
            if (added > 0) {
                liquid.setStackUnchecked(stack.copyWithAmount(stored + added));
            }
        }
        if (added < stack.getAmount()) {
            pendingLiquid.add(stack.copyWithAmount(stack.getAmount() - added));
        }
    }

    public AugmentableMachineEnergy<WetSieveTile> energy() {
        return energy;
    }

    public IExtendedFluidTank liquid() {
        return liquid;
    }

    public int lineCount() {
        return lines.size();
    }

    public long energyUsed() {
        return energyUsed;
    }

    public int progressTicks() {
        return progressTicks(0);
    }

    public int progressTicks(int line) {
        return lines.get(line).progress;
    }

    public double scaledProgress() {
        return scaledProgress(0);
    }

    public double scaledProgress(int line) {
        var state = lines.get(line);
        return state.duration == 0 ? 0 : Math.min(1, (double) state.progress / state.duration);
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableLong.create(this::energyUsed, value -> energyUsed = value));
        for (var line : lines) {
            menu.track(SyncableInt.create(() -> line.progress, value -> line.progress = value));
            menu.track(SyncableInt.create(() -> line.duration, value -> line.duration = value));
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!pendingLiquid.isEmpty()) {
            var stored = new ListTag();
            pendingLiquid.forEach(stack -> stored.add(stack.save(registries)));
            tag.put(PENDING_LIQUID, stored);
        }
        if (lineCount() == 1) {
            var work = lines.getFirst().saveWork();
            if (!work.isEmpty()) {
                tag.put(WORK, work);
            }
        } else {
            var work = new ListTag();
            lines.forEach(line -> work.add(line.saveWork()));
            tag.put(FACTORY_WORK, work);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pendingLiquid.clear();
        var savedTanks = tag.getList(SerializationConstants.FLUID_TANKS, Tag.TAG_COMPOUND);
        if (savedTanks.size() > 1 || !savedTanks.isEmpty() && savedTanks.getCompound(0).getByte(SerializationConstants.TANK) != 0) {
            // Read the original sparse indexed tanks before discarding their old layout.
            liquid.setStackUnchecked(FluidStack.EMPTY);
            for (int i = 0; i < savedTanks.size(); i++) {
                restoreLiquid(FluidStack.parseOptional(registries, savedTanks.getCompound(i).getCompound(SerializationConstants.STORED)));
            }
        }
        var pending = tag.getList(PENDING_LIQUID, Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            restoreLiquid(FluidStack.parseOptional(registries, pending.getCompound(i)));
        }
        var work = tag.getList(FACTORY_WORK, Tag.TAG_COMPOUND);
        for (int i = 0; i < lineCount(); i++) {
            lines.get(i).loadWork(i < work.size() ? work.getCompound(i) : i == 0 ? tag.getCompound(WORK) : new CompoundTag());
        }
    }

    @Override
    public AttachedFluids collectFluidTanks(DataComponentMap.Builder builder, List<IExtendedFluidTank> tanks) {
        if (pendingLiquid.isEmpty()) {
            return super.collectFluidTanks(builder, tanks);
        }
        var stacks = new ArrayList<FluidStack>(pendingLiquid.size() + 1);
        stacks.add(liquid.getFluid().copy());
        pendingLiquid.forEach(stack -> stacks.add(stack.copy()));
        return new AttachedFluids(stacks);
    }

    @Override
    public void applyFluidTanks(DataComponentInput input, List<IExtendedFluidTank> tanks, AttachedFluids attached) {
        liquid.setStackUnchecked(FluidStack.EMPTY);
        pendingLiquid.clear();
        attached.containers().forEach(this::restoreLiquid);
    }

    @Override
    public IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        return new UpgradeData(saveWithoutMetadata(registries));
    }

    @Override
    public void parseUpgradeData(HolderLookup.Provider registries, IUpgradeData data) {
        if (data instanceof UpgradeData snapshot) {
            loadWithComponents(snapshot.state(), registries);
        } else {
            super.parseUpgradeData(registries, data);
        }
    }

    private record UpgradeData(CompoundTag state) implements IUpgradeData {
    }

    private static final class Line {
        private SealableInputSlot input;
        private OutputInventorySlot fine;
        private OutputInventorySlot coarse;
        private ResourceLocation activeRecipe;
        private String signature = "";
        private int progress;
        private int duration;
        private boolean hasWorkFor(MachineRecipeIndex.Entry<WetSievingRecipe> entry) {
            return entry.holder().id().equals(activeRecipe) && entry.signature().equals(signature);
        }

        private void clearWork() {
            progress = 0;
            activeRecipe = null;
            signature = "";
            duration = 0;
        }

        private CompoundTag saveWork() {
            var tag = new CompoundTag();
            if (progress > 0 && activeRecipe != null) {
                tag.putInt("ticks", progress);
                tag.putString("recipe", activeRecipe.toString());
                tag.putString("signature", signature);
            }
            return tag;
        }

        private void loadWork(CompoundTag tag) {
            activeRecipe = ResourceLocation.tryParse(tag.getString("recipe"));
            signature = tag.getString("signature");
            progress = activeRecipe == null || signature.isEmpty() ? 0 : Math.clamp(tag.getInt("ticks"), 0, 72_000);
            duration = 0;
        }
    }
}
