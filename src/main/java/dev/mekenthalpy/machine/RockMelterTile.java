package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.forgebound.ForgeboundMeltingBridge;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.AdaptiveMetalworkingRecipes;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.RockMeltingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.upgrade.IUpgradeData;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public final class RockMelterTile extends EnthalpyConfigurableTile implements MachineUpgrades.HeatRecoveryHost {
    private static final String LINES = "mekenthalpy_rock_melting_lines";
    private static final MachineRecipeIndex<SingleRecipeInput, RockMeltingRecipe> RECIPES =
            new MachineRecipeIndex<>(AdaptiveMetalworkingRecipes::melting, AdaptiveMetalworkingRecipes.MELTING_SIGNATURE);

    private List<Line> lines;
    private AugmentableMachineEnergy<RockMelterTile> energy;
    private EnergyInventorySlot chargeSlot;
    private int firstLine;
    private long energyUsed;

    public RockMelterTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        items.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, lines.stream().<IInventorySlot>map(line -> line.input).toList()));
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, chargeSlot));
        items.setDataType(DataType.INPUT, RelativeSide.LEFT);
        items.setDataType(DataType.ENERGY, RelativeSide.BOTTOM);

        var fluid = configComponent.getConfig(TransmissionType.FLUID);
        fluid.addSlotInfo(DataType.OUTPUT, new FluidSlotInfo(false, true, lines.stream().map(line -> line.output).toList()));
        fluid.setDataType(DataType.OUTPUT, RelativeSide.RIGHT);

        var power = configComponent.setupInputConfig(TransmissionType.ENERGY, energy);
        power.setDataType(DataType.INPUT, RelativeSide.TOP);
        power.setDataType(DataType.INPUT, RelativeSide.BOTTOM);
        ejectorComponent = new TileComponentEjector(this);
        ejectorComponent.setOutputData(configComponent, TransmissionType.FLUID);
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        var holder = FluidTankHelper.forSideWithConfig(this);
        int count = ((RockMelterBlocks.MelterBlock) getBlockHolder().value()).variant().lines();
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            allocated.add(new Line(holder.addTank(AugmentableFluidTank.output(this, RockMeltingRecipe.TANK_CAPACITY, listener))));
        }
        lines = List.copyOf(allocated);
        return holder.build();
    }

    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        var holder = EnergyContainerHelper.forSideWithConfig(this);
        energy = new AugmentableMachineEnergy<>(this, listener);
        holder.addContainer(energy);
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        boolean factory = lineCount() > 1;
        chargeSlot = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener,
                factory ? FactoryGridLayout.POWER_SLOT_X : 137, factory ? FactoryGridLayout.PRIMARY_INPUT_Y : 55);
        holder.addSlot(chargeSlot);
        for (int i = 0; i < lineCount(); i++) {
            Line line = lines.get(i);
            line.input = new SealableInputSlot(this::acceptsItem, listener,
                    factory ? FactoryGridLayout.processX(i, lineCount()) : 46,
                    factory ? FactoryGridLayout.PRIMARY_INPUT_Y : 35);
            holder.addSlot(line.input);
        }
        return holder.build();
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        chargeSlot.fillContainerOrConvert();
        var level = (ServerLevel) getLevel();
        var indexed = RECIPES.entries(level);
        if (isSorting()) {
            FactoryInputSorting.single(lines.stream().filter(line -> line.progress == 0).map(line -> line.input).toList(),
                    stack -> indexed.stream().map(entry -> entry.holder().value()).filter(recipe -> recipe.input().ingredient().test(stack))
                            .mapToInt(recipe -> recipe.input().count()).min().orElse(0));
        }
        var stats = MachineUpgrades.stats(this);
        boolean enabled = canFunction();
        energyUsed = 0;
        for (int offset = 0; offset < lineCount(); offset++) {
            var line = lines.get((firstLine + offset) % lineCount());
            energyUsed += ProcessingRounds.process(rounds -> process(level, line, indexed, stats, enabled, rounds));
        }
        firstLine = (firstLine + 1) % lineCount();
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private long process(ServerLevel level, Line line, List<MachineRecipeIndex.Entry<RockMeltingRecipe>> indexed,
                         MachineUpgrades.Stats stats, boolean enabled, ProcessingRounds rounds) {
        long now = level.getGameTime();
        var match = findRecipe(level, line, indexed);
        boolean sameRecipe = match != null && match.recipe().holder().id().equals(line.recipe) && match.signature().equals(line.signature);
        if ((line.progress > 0 && !sameRecipe) || (line.warmUntil != 0 && now >= line.warmUntil)) {
            line.clear();
            markForSave();
        }
        if (match == null || !enabled) {
            return 0;
        }

        var recipe = match.recipe().holder().value();
        if (!recipe.input().test(line.input.recipeStack())
                || !line.output.insert(match.output(), Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return 0;
        }
        boolean starting = line.progress == 0;
        int duration = line.duration;
        long cost = line.cost;
        boolean recovered = line.recovered;
        if (starting) {
            duration = stats.processingTicks(MekanismUtils.getTicks(this, recipe.ticks()));
        }
        if (!rounds.permits(this, stats, match.recipe().holder().id(), recipe.ticks(), duration, line.progress)) {
            return 0;
        }
        if (starting) {
            long nominal = stats.processingEnergyPerTick(this, recipe.ticks(), MekanismUtils.getEnergyPerTick(this, recipe.energyPerTick()));
            long floor = Math.ceilDiv(recipe.minimumEnergy(), duration);
            boolean warm = sameRecipe && now < line.warmUntil;
            cost = Math.max(floor, warm ? stats.warmEnergyPerTick(nominal) : nominal);
            recovered = warm && cost < Math.max(floor, nominal);
        }
        if (energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
            return 0;
        }

        energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
        if (starting) {
            line.recipe = match.recipe().holder().id();
            line.signature = match.signature();
            line.duration = duration;
            line.cost = cost;
            line.recovered = recovered;
            line.warmUntil = 0;
        }
        if (++line.progress >= line.duration) {
            line.input.shrinkStack(recipe.input().count(), Action.EXECUTE);
            line.output.insert(match.output(), Action.EXECUTE, AutomationType.INTERNAL);
            line.clearBatch();
            if (recipe.heatRetentionTicks() == 0) {
                line.clear();
            } else {
                line.warmUntil = now + recipe.heatRetentionTicks();
            }
        }
        markForSave();
        return cost;
    }

    private static Batch findRecipe(ServerLevel level, Line line, List<MachineRecipeIndex.Entry<RockMeltingRecipe>> indexed) {
        ItemStack input = line.input.recipeStack();
        if (input.isEmpty()) {
            return null;
        }
        Batch ready = null;
        for (var candidate : indexed) {
            var recipe = candidate.holder().value();
            if (!recipe.input().ingredient().test(input)) {
                continue;
            }
            boolean paid = line.progress > 0 && candidate.holder().id().equals(line.recipe);
            if (!paid && (ready != null || !recipe.input().test(input))) {
                continue;
            }
            var output = ForgeboundMeltingBridge.output(level, candidate.holder(), input);
            if (output.isEmpty()) {
                continue;
            }
            String signature = candidate.signature();
            if (!FluidStack.matches(output, recipe.output())) {
                signature += "|" + output.save(level.registryAccess());
            }
            var batch = new Batch(candidate, signature, output);
            if (paid) {
                return batch;
            }
            ready = batch;
        }
        return ready;
    }

    private boolean acceptsItem(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || RECIPES.entries(level).stream()
                .anyMatch(entry -> entry.holder().value().input().ingredient().test(stack)
                        && !ForgeboundMeltingBridge.output(level, entry.holder(), stack).isEmpty());
    }

    private record Batch(MachineRecipeIndex.Entry<RockMeltingRecipe> recipe, String signature, FluidStack output) {
    }

    public int lineCount() {
        return lines.size();
    }

    public IExtendedFluidTank outputTank(int line) {
        return lines.get(line).output;
    }

    public int progressTicks(int line) {
        return lines.get(line).progress;
    }

    public double scaledProgress(int line) {
        Line state = lines.get(line);
        return state.duration == 0 ? 0 : (double) state.progress / state.duration;
    }

    public boolean recoveredHeat(int line) {
        return lines.get(line).recovered;
    }

    public AugmentableMachineEnergy<RockMelterTile> energy() {
        return energy;
    }

    public long energyUsed() {
        return energyUsed;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableLong.create(this::energyUsed, value -> energyUsed = value));
        for (Line line : lines) {
            menu.track(SyncableInt.create(() -> line.progress, value -> line.progress = value));
            menu.track(SyncableInt.create(() -> line.duration, value -> line.duration = value));
            menu.track(SyncableBoolean.create(() -> line.recovered, value -> line.recovered = value));
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        var stored = new ListTag();
        lines.forEach(line -> stored.add(line.saveWork()));
        tag.put(LINES, stored);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var stored = tag.getList(LINES, Tag.TAG_COMPOUND);
        for (int i = 0; i < lineCount(); i++) {
            lines.get(i).loadWork(stored.getCompound(i));
        }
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
        private final IExtendedFluidTank output;
        private SealableInputSlot input;
        private ResourceLocation recipe;
        private String signature = "";
        private int progress;
        private int duration;
        private long cost;
        private boolean recovered;
        private long warmUntil;

        private Line(IExtendedFluidTank output) {
            this.output = output;
        }

        private void clearBatch() {
            progress = duration = 0;
            cost = 0;
            recovered = false;
        }

        private void clear() {
            clearBatch();
            recipe = null;
            signature = "";
            warmUntil = 0;
        }

        private CompoundTag saveWork() {
            var work = new CompoundTag();
            if (recipe != null) {
                work.putString("recipe", recipe.toString());
                work.putString("signature", signature);
                if (progress > 0) {
                    work.putInt("progress", progress);
                    work.putInt("duration", duration);
                    work.putLong("cost", cost);
                    work.putBoolean("recovered", recovered);
                } else {
                    work.putLong("warm_until", warmUntil);
                }
            }
            return work;
        }

        private void loadWork(CompoundTag work) {
            clear();
            if (work.isEmpty()) {
                return;
            }
            recipe = ResourceLocation.tryParse(work.getString("recipe"));
            signature = work.getString("signature");
            progress = work.getInt("progress");
            duration = work.getInt("duration");
            cost = work.getLong("cost");
            recovered = work.getBoolean("recovered");
            warmUntil = Math.max(0, work.getLong("warm_until"));
            if (recipe == null || signature.isEmpty() || progress < 0 || (progress > 0
                    && (duration <= progress || duration > RockMeltingRecipe.MAX_TICKS || cost <= 0 || warmUntil != 0))) {
                clear();
            }
        }
    }
}
