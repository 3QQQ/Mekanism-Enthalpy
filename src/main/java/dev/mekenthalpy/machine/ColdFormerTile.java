package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.forgebound.ForgeboundCastingBridge;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.AdaptiveMetalworkingRecipes;
import dev.mekenthalpy.recipe.ColdFormingRecipe;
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
import mekanism.common.inventory.container.slot.ContainerSlotType;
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

public final class ColdFormerTile extends EnthalpyConfigurableTile {
    private static final String WORK = "mekenthalpy_cold_forming_work";
    private static final MachineRecipeIndex<ColdFormingRecipe.Input, ColdFormingRecipe> RECIPES =
            new MachineRecipeIndex<>(AdaptiveMetalworkingRecipes::casting, AdaptiveMetalworkingRecipes.CASTING_SIGNATURE);

    private AugmentableMachineEnergy<ColdFormerTile> energy;
    private IExtendedFluidTank liquid;
    private SealableInputSlot mold;
    private EnergyInventorySlot charger;
    private FactoryFluidContainerSlot inletContainer;
    private List<Line> lines;
    private ResourceLocation activeRecipe;
    private String signature = "";
    private int firstLine;
    private long energyUsed;

    public ColdFormerTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        items.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, mold));
        items.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, lines.stream().<IInventorySlot>map(line -> line.output).toList()));
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, charger));
        MachinePortRoles.items(items);
        items.setDataType(DataType.INPUT, RelativeSide.LEFT);
        items.setDataType(DataType.OUTPUT, RelativeSide.FRONT);
        items.setDataType(DataType.ENERGY, RelativeSide.BOTTOM);

        var fluids = configComponent.getConfig(TransmissionType.FLUID);
        fluids.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, liquid));
        fluids.setDataType(DataType.INPUT, RelativeSide.BACK);
        fluids.setCanEject(false);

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
        liquid = holder.addTank(AugmentableFluidTank.input(this, ColdFormingRecipe.TANK_CAPACITY * variantLines(), this::acceptsLiquid, listener));
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        int count = variantLines();
        boolean factory = count > 1;
        var layout = FactoryGridLayout.COLD_FORMING;
        mold = new SealableInputSlot(this::acceptsMold, listener, factory ? layout.laneX(count / 2, count) : SingleMachineLayout.INPUT_X,
                factory ? FactoryGridLayout.FLUID_INPUT_Y : SingleMachineLayout.MIDDLE_Y);
        mold.setSlotType(ContainerSlotType.EXTRA);
        charger = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener,
                factory ? FactoryGridLayout.FLUID_POWER_X : SingleMachineLayout.RIGHT_X,
                factory ? FactoryGridLayout.FLUID_POWER_Y : SingleMachineLayout.MIDDLE_Y);
        holder.addSlot(mold);
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            var output = OutputInventorySlot.at(listener, factory ? layout.laneX(i, count) : SingleMachineLayout.OUTPUT_X,
                    factory ? FactoryGridLayout.FLUID_BUCKET_Y : SingleMachineLayout.MIDDLE_Y);
            allocated.add(new Line(output));
            holder.addSlot(output);
            if (i == 0) {
                holder.addSlot(charger);
            }
        }
        lines = List.copyOf(allocated);
        if (factory) {
            inletContainer = new FactoryFluidContainerSlot(liquid, true, listener, layout.tankX(0, count) + 1, FactoryGridLayout.FLUID_BUCKET_Y);
            holder.addSlot(inletContainer);
        }
        return holder.build();
    }

    private int variantLines() {
        return factoryLines(((ColdFormerBlocks.FormerBlock) getBlockHolder().value()).variant().lines());
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        charger.fillContainerOrConvert();
        if (inletContainer != null) {
            inletContainer.transferContainer();
        }
        energyUsed = 0;
        processWithCooling(this::processWork, () -> energyUsed);
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private void processWork() {
        var level = (ServerLevel) getLevel();
        var match = selectRecipe(level);
        if (match != null && canFunction()) {
            var stats = MachineUpgrades.stats(this);
            int rounds = lines.stream().anyMatch(line -> line.progress > 0) ? 1
                    : stats.processingOperations(this, match.holder().value().ticks());
            ProcessingRounds.shared(this, rounds, () -> energyUsed, () -> advance(level, match, stats));
        }
        firstLine = (firstLine + 1) % lineCount();
        if (lines.stream().noneMatch(line -> line.progress > 0)) {
            activeRecipe = null;
            signature = "";
        }
    }

    private MachineRecipeIndex.Entry<ColdFormingRecipe> selectRecipe(ServerLevel level) {
        var indexed = RECIPES.entries(level);
        var batch = new ColdFormingRecipe.Input(mold.recipeStack(), liquid.getFluid());
        if (activeRecipe != null) {
            for (var entry : indexed) {
                var recipe = entry.holder().value();
                if (entry.holder().id().equals(activeRecipe) && entry.signature().equals(signature)
                        && (recipe.matchesMold(batch.mold()) || recipe.consumeMold() && batch.mold().isEmpty() && !mold.sealed())
                        && (batch.liquid().isEmpty() || recipe.liquid().ingredient().test(batch.liquid()))) {
                    return entry;
                }
            }
            lines.forEach(Line::clearWork);
            activeRecipe = null;
            signature = "";
            markForSave();
        }
        boolean claimed = false;
        for (var entry : indexed) {
            var recipe = entry.holder().value();
            if (!recipe.matchesMold(batch.mold()) || !recipe.liquid().ingredient().test(batch.liquid())) continue;
            if (claimed && AdaptiveMetalworkingRecipes.isCasting(entry.holder().id())) break;
            if (batch.liquid().getAmount() >= recipe.liquid().amount()) return entry;
            claimed = true;
        }
        return null;
    }

    private void advance(ServerLevel level, MachineRecipeIndex.Entry<ColdFormingRecipe> match, MachineUpgrades.Stats stats) {
        var recipe = match.holder().value();
        int volume = recipe.liquid().amount();
        int budget = liquid.getFluidAmount();
        int molds = recipe.consumeMold() ? mold.getCount() : Integer.MAX_VALUE;
        if (budget < volume || molds == 0) {
            return;
        }
        var output = ForgeboundCastingBridge.output(level, match.holder(), mold.recipeStack(), liquid.getFluid());
        if (output.isEmpty()) {
            return;
        }
        int duration = stats.processingTicks(MekanismUtils.getTicks(this, recipe.ticks()));
        long fee = stats.processingEnergyPerTick(this, recipe.ticks(), MekanismUtils.getEnergyPerTick(this, recipe.energyPerTick()));
        int paidMask = 0;
        int emptyMask = 0;
        for (int i = 0; i < lineCount(); i++) {
            var line = lines.get(i);
            if (line.progress > 0) {
                paidMask |= 1 << i;
            } else if (line.output.isEmpty()) {
                emptyMask |= 1 << i;
            }
        }

        // Keep a complete dose for paid work, then start in empty output columns before stacking more.
        for (int pass = 0; pass < 3; pass++) {
            boolean resume = pass == 0;
            boolean emptyOutput = pass == 1;
            for (int offset = 0; offset < lineCount() && budget >= volume && molds > 0; offset++) {
                int i = (firstLine + offset) % lineCount();
                var line = lines.get(i);
                boolean paid = (paidMask & (1 << i)) != 0;
                boolean wasEmpty = (emptyMask & (1 << i)) != 0;
                if (paid != resume || (!resume && emptyOutput != wasEmpty)) {
                    continue;
                }
                if (paid) {
                    budget -= volume;
                    molds--;
                }
                if (!line.output.insertItem(output, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
                    continue;
                }
                long cost = paid ? line.fee : fee;
                if (energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
                    continue;
                }

                if (!paid) {
                    budget -= volume;
                    molds--;
                }
                energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
                energyUsed += cost;
                if (!paid) {
                    activeRecipe = match.holder().id();
                    signature = match.signature();
                    line.duration = duration;
                    line.fee = fee;
                }
                if (++line.progress >= line.duration) {
                    liquid.extract(volume, Action.EXECUTE, AutomationType.INTERNAL);
                    if (recipe.consumeMold()) {
                        mold.shrinkStack(1, Action.EXECUTE);
                    }
                    line.output.insertItem(output, Action.EXECUTE, AutomationType.INTERNAL);
                    line.clearWork();
                }
                markForSave();
            }
        }
    }

    private boolean acceptsMold(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || RECIPES.entries(level).stream()
                .anyMatch(entry -> entry.holder().value().mold().filter(ingredient -> ingredient.test(stack)).isPresent());
    }

    private boolean acceptsLiquid(FluidStack stack) {
        return !(getLevel() instanceof ServerLevel level) || RECIPES.entries(level).stream()
                .anyMatch(entry -> entry.holder().value().liquid().ingredient().test(stack));
    }

    public AugmentableMachineEnergy<ColdFormerTile> energy() {
        return energy;
    }

    public long energyUsed() {
        return energyUsed;
    }

    public IExtendedFluidTank liquid() {
        return liquid;
    }

    public int lineCount() {
        return lines.size();
    }

    public static int inletContainerIndex(int lines) {
        return lines > 1 ? lines + 2 : -1;
    }

    @Override
    public int upgradeTailStart() {
        return inletContainerIndex(lineCount());
    }

    public int progressTicks(int line) {
        return lines.get(line).progress;
    }

    public double scaledProgress(int line) {
        var state = lines.get(line);
        return state.duration == 0 ? 0 : (double) state.progress / state.duration;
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
        if (activeRecipe != null) {
            var work = new CompoundTag();
            work.putString("recipe", activeRecipe.toString());
            work.putString("signature", signature);
            var states = new ListTag();
            lines.forEach(line -> states.add(line.save()));
            work.put("lines", states);
            tag.put(WORK, work);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var work = tag.getCompound(WORK);
        signature = work.getString("signature");
        activeRecipe = signature.isEmpty() ? null : ResourceLocation.tryParse(work.getString("recipe"));
        var states = work.getList("lines", Tag.TAG_COMPOUND);
        for (int i = 0; i < lineCount(); i++) {
            var line = lines.get(i);
            line.clearWork();
            if (activeRecipe != null && !signature.isEmpty() && i < states.size()) {
                line.load(states.getCompound(i));
            }
        }
    }

    @Override
    public IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        return new UpgradeData(saveWithoutMetadata(registries), upgradeTailStart());
    }

    @Override
    public void parseUpgradeData(HolderLookup.Provider registries, IUpgradeData data) {
        if (data instanceof UpgradeData snapshot) {
            loadWithComponents(FactoryFluidContainerSlot.moveSavedSlot(snapshot.state(), snapshot.inletIndex(), upgradeTailStart()),
                    registries);
        } else {
            super.parseUpgradeData(registries, data);
        }
    }

    @Override
    public void applyInventorySlots(BlockEntity.DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        super.applyInventorySlots(input, inletContainer == null ? slots : FactoryFluidContainerSlot.slotsForAttachment(slots, attached, 1), attached);
    }

    private record UpgradeData(CompoundTag state, int inletIndex) implements IUpgradeData {
    }

    private static final class Line {
        private final OutputInventorySlot output;
        private int progress;
        private int duration;
        private long fee;

        private Line(OutputInventorySlot output) {
            this.output = output;
        }

        private void clearWork() {
            progress = 0;
            duration = 0;
            fee = 0;
        }

        private CompoundTag save() {
            var tag = new CompoundTag();
            if (progress > 0) {
                tag.putInt("progress", progress);
                tag.putInt("duration", duration);
                tag.putLong("fee", fee);
            }
            return tag;
        }

        private void load(CompoundTag tag) {
            int savedProgress = tag.getInt("progress");
            int savedDuration = tag.getInt("duration");
            long savedFee = tag.getLong("fee");
            if (savedProgress > 0 && savedProgress < savedDuration && savedDuration <= 72_000 && savedFee > 0) {
                progress = savedProgress;
                duration = savedDuration;
                fee = savedFee;
            }
        }
    }
}
