package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.AdaptivePressingRecipes;
import dev.mekenthalpy.recipe.AdaptiveBrewingRecipes;
import dev.mekenthalpy.recipe.BulkBrewingRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.SolidProcessingRecipe;
import dev.mekenthalpy.recipe.SolidProcessingRecipe.Kind;
import dev.mekenthalpy.recipe.SolidProcessingRecipe.OutputCounts;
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
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.container.slot.SlotOverlay;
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
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import org.jetbrains.annotations.Nullable;

public final class SolidProcessorTile extends ExperienceProducerTile
        implements MachineUpgrades.CyclicalProcessingHost, MachineUpgrades.ByproductOverflowHost, MachineUpgrades.ByproductEnrichmentHost {
    private static final String WORK = "mekenthalpy_solid_processing_work";
    @Nullable
    private final MachineRecipeIndex<SingleRecipeInput, SolidProcessingRecipe> recipes;
    private final MachineRecipeIndex<BulkBrewingRecipe.Input, BulkBrewingRecipe> bulkRecipes;
    private final ProcessingReturn.Routes<SolidProcessingRecipe> routes = new ProcessingReturn.Routes<>(SolidProcessorTile::canFollow);
    private final LinkedProcessing links = new LinkedProcessing();

    private AugmentableMachineEnergy<SolidProcessorTile> energy;
    private IExtendedFluidTank liquid;
    private IExtendedFluidTank brewOutput;
    private EnergyInventorySlot charger;
    private SealableInputSlot sharedItem;
    private OutputInventorySlot sharedOutput;
    private BrewingContainerSlot inletContainer;
    private OutputInventorySlot emptiedContainer;
    private BrewingContainerSlot outletContainer;
    private OutputInventorySlot filledContainer;
    private List<Line> lines;
    private ResourceLocation activeRecipe;
    private String signature = "";
    private boolean bulkWork;
    private int firstLine;
    private long energyUsed;

    public SolidProcessorTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var kind = variant().kind();
        recipes = switch (kind) {
            case BREWING -> null;
            case PRESSING -> new MachineRecipeIndex<>(AdaptivePressingRecipes::recipes, SolidProcessingRecipe.signatureCodecFor(kind));
            default -> new MachineRecipeIndex<>(kind::type, SolidProcessingRecipe.signatureCodecFor(kind));
        };
        bulkRecipes = kind == Kind.BREWING ? new MachineRecipeIndex<>(BulkBrewingRecipe.TYPE, BulkBrewingRecipe.CODEC.codec()) : null;
        var items = configComponent.getConfig(TransmissionType.ITEM);
        var inputSlots = new ArrayList<IInventorySlot>(lineCount() + 1);
        lines.forEach(line -> inputSlots.add(line.input));
        if (kind.hasSharedItem()) {
            inputSlots.add(sharedItem);
        }
        var mainOutputs = lines.stream().<IInventorySlot>map(line -> line.primary).toList();
        var outputSlots = new ArrayList<>(mainOutputs);
        DataType primary = kind.hasExtraOutput() ? DataType.OUTPUT_1 : DataType.OUTPUT;
        if (kind.hasExtraOutput()) {
            items.addSlotInfo(DataType.OUTPUT_1, new InventorySlotInfo(false, true, mainOutputs));
            var secondarySlots = new ArrayList<IInventorySlot>(lineCount() + 1);
            if (kind.hasSecondary()) {
                lines.forEach(line -> secondarySlots.add(line.secondary));
            }
            secondarySlots.add(sharedOutput);
            items.addSlotInfo(DataType.OUTPUT_2, new InventorySlotInfo(false, true, secondarySlots));
            outputSlots.addAll(secondarySlots);
            items.setDataType(DataType.OUTPUT_2, RelativeSide.RIGHT);
        }
        if (kind.hasSharedItem()) {
            items.addSlotInfo(DataType.EXTRA, new InventorySlotInfo(true, false, sharedItem));
            items.setDataType(DataType.EXTRA, RelativeSide.RIGHT);
        }
        if (bulkRecipes != null) {
            inputSlots.add(inletContainer);
            inputSlots.add(outletContainer);
            outputSlots.add(emptiedContainer);
            outputSlots.add(filledContainer);
            items.addSlotInfo(DataType.INPUT_1, new InventorySlotInfo(true, false, inletContainer));
            items.addSlotInfo(DataType.INPUT_2, new InventorySlotInfo(true, false, outletContainer));
            items.addSlotInfo(DataType.OUTPUT_1, new InventorySlotInfo(false, true, emptiedContainer));
            items.addSlotInfo(DataType.OUTPUT_2, new InventorySlotInfo(false, true, filledContainer));
        }
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, charger));
        MachinePortRoles.groupedItems(items, inputSlots, outputSlots);
        items.setDataType(DataType.INPUT, RelativeSide.LEFT);
        items.setDataType(primary, RelativeSide.FRONT);
        items.setDataType(DataType.ENERGY, RelativeSide.BOTTOM);

        if (bulkRecipes != null) {
            var fluids = configComponent.getConfig(TransmissionType.FLUID);
            fluids.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, liquid));
            fluids.addSlotInfo(DataType.OUTPUT, new FluidSlotInfo(false, true, brewOutput));
            MachinePortRoles.fluids(fluids);
            fluids.setDataType(DataType.INPUT, RelativeSide.BACK);
            fluids.setDataType(DataType.OUTPUT, RelativeSide.FRONT);
        } else if (kind.hasTank()) {
            var fluids = configComponent.getConfig(TransmissionType.FLUID);
            boolean input = kind.hasFluidInput();
            DataType port = input ? DataType.INPUT : DataType.OUTPUT;
            fluids.addSlotInfo(port, new FluidSlotInfo(input, !input, liquid));
            fluids.setDataType(port, RelativeSide.BACK);
            fluids.setCanEject(!input);
        }
        setupEnergyInput(energy);

        ejectorComponent = new TileComponentEjector(this);
        ejectorComponent.setOutputData(configComponent, TransmissionType.ITEM);
        if (kind.hasFluidOutput() || bulkRecipes != null) {
            ejectorComponent.setOutputData(configComponent, TransmissionType.FLUID);
        }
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
        var kind = variant().kind();
        if (!kind.hasTank() && kind != Kind.BREWING) {
            return super.getInitialFluidTanks(listener);
        }
        var holder = FluidTankHelper.forSideWithConfig(this);
        int capacity = SolidProcessingRecipe.TANK_CAPACITY * factoryLines(variant().lines());
        liquid = holder.addTank(kind.hasFluidInput() || kind == Kind.BREWING
                ? AugmentableFluidTank.input(this, capacity, this::acceptsLiquid, listener)
                : AugmentableFluidTank.output(this, capacity, listener));
        if (kind == Kind.BREWING) {
            brewOutput = holder.addTank(AugmentableFluidTank.output(this, capacity, listener));
        }
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        var variant = variant();
        int count = factoryLines(variant.lines());
        boolean factory = count > 1;
        boolean hasSharedItem = variant.kind().hasSharedItem();
        var layout = variant.layout();
        boolean brewing = variant.kind() == Kind.BREWING;
        int chargeX = brewing ? SingleMachineLayout.CENTER_X :
                variant.kind().hasFluidInput() ? SingleMachineLayout.RIGHT_X : SingleMachineLayout.LEFT_X;
        int inputY = hasSharedItem ? SingleMachineLayout.PAIR_TOP_Y : SingleMachineLayout.MIDDLE_Y;
        int productY = variant.kind().hasSecondary() ? SingleMachineLayout.TOP_Y :
                variant.kind().hasExtraOutput() ? SingleMachineLayout.PAIR_TOP_Y : SingleMachineLayout.MIDDLE_Y;
        charger = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener,
                factory ? FactoryGridLayout.FLUID_POWER_X : chargeX,
                factory ? FactoryGridLayout.FLUID_POWER_Y : brewing ? SingleMachineLayout.BOTTOM_Y : SingleMachineLayout.MIDDLE_Y);
        var allocated = new ArrayList<Line>(count);
        for (int i = 0; i < count; i++) {
            int x = layout.laneX(i, count);
            var input = new SealableInputSlot(this::acceptsMaterial, listener, factory ? x : SingleMachineLayout.INPUT_X,
                    factory ? FactoryGridLayout.FLUID_INPUT_Y : inputY);
            var primary = OutputInventorySlot.at(listener, factory ? x : SingleMachineLayout.OUTPUT_X, factory ? layout.outputY() : productY);
            holder.addSlot(input);
            holder.addSlot(primary);
            OutputInventorySlot secondary = null;
            if (variant.kind().hasSecondary()) {
                secondary = OutputInventorySlot.at(listener, factory ? x : SingleMachineLayout.OUTPUT_X,
                        factory ? layout.secondaryOutputY() : SingleMachineLayout.MIDDLE_Y);
                holder.addSlot(secondary);
            }
            allocated.add(new Line(input, primary, secondary));
            if (i == 0) {
                holder.addSlot(charger);
                if (hasSharedItem) {
                    sharedItem = new SealableInputSlot(this::acceptsSharedItem, listener,
                            factory ? FactoryGridLayout.SHARED_INPUT_X : SingleMachineLayout.INPUT_X,
                            factory ? FactoryGridLayout.FLUID_INPUT_Y : SingleMachineLayout.PAIR_BOTTOM_Y);
                    sharedItem.setSlotType(ContainerSlotType.EXTRA);
                    holder.addSlot(sharedItem);
                }
            }
        }
        lines = List.copyOf(allocated);
        if (variant.kind().hasExtraOutput()) {
            int y = variant.kind().hasSecondary() ? layout.secondaryOutputY() : layout.outputY();
            int singleY = variant.kind().hasSecondary() ? SingleMachineLayout.BOTTOM_Y : SingleMachineLayout.PAIR_BOTTOM_Y;
            sharedOutput = OutputInventorySlot.at(listener, factory ? layout.rightSlotX(count) : SingleMachineLayout.OUTPUT_X,
                    factory ? y : singleY);
            holder.addSlot(sharedOutput);
        }
        if (brewing) {
            int y = factory ? FactoryGridLayout.FLUID_BUCKET_Y : 71;
            int returnY = factory ? FactoryGridLayout.FLUID_CONTAINER_RETURN_Y : y;
            int inletX = factory ? layout.tankX(0, count) + 1 : SingleMachineLayout.LEFT_X - SingleMachineLayout.SLOT / 2;
            int outletX = factory ? layout.tankX(1, count) + 1 : SingleMachineLayout.RIGHT_X - SingleMachineLayout.SLOT / 2;
            inletContainer = new BrewingContainerSlot(liquid, true, listener, inletX, y);
            emptiedContainer = OutputInventorySlot.at(listener, factory ? inletX : inletX + 18, returnY);
            outletContainer = new BrewingContainerSlot(brewOutput, false, listener, outletX, y);
            filledContainer = OutputInventorySlot.at(listener, factory ? outletX : outletX + 18, returnY);
            emptiedContainer.setSlotOverlay(SlotOverlay.OUTPUT);
            filledContainer.setSlotOverlay(SlotOverlay.OUTPUT);
            holder.addSlot(inletContainer);
            holder.addSlot(emptiedContainer);
            holder.addSlot(outletContainer);
            holder.addSlot(filledContainer);
        }
        return holder.build();
    }

    public SolidProcessorBlocks.Variant variant() {
        return ((SolidProcessorBlocks.ProcessorBlock) getBlockHolder().value()).variant();
    }

    public boolean isExtraOutputSlot(IInventorySlot slot) {
        return sharedOutput == slot;
    }

    @Override
    public boolean supportsByproductOverflow() {
        return variant().kind().hasExtraOutput();
    }

    @Override
    public boolean supportsByproductEnrichment() {
        return variant().kind().hasExtraOutput();
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        charger.fillContainerOrConvert();
        if (bulkRecipes != null) {
            inletContainer.transfer(emptiedContainer);
            outletContainer.transfer(filledContainer);
        }
        energyUsed = 0;
        processWithCooling(this::processWork, () -> energyUsed);
        setActive(energyUsed > 0);
        return sendUpdate;
    }

    private void processWork() {
        var level = (ServerLevel) getLevel();
        var stats = MachineUpgrades.stats(this);
        boolean enabled = canFunction();
        var bulk = bulkWork ? selectBulk(level) : null;
        if (bulkWork && bulk == null) {
            lines.forEach(Line::clearWork);
            bulkWork = false;
            activeRecipe = null;
            signature = "";
            markForSave();
        }
        if (bulk == null) {
            boolean idleBrewer = bulkRecipes != null && activeRecipe == null
                    && (sharedItem.recipeStack().isEmpty() || lines.stream().allMatch(line -> line.input.recipeStack().isEmpty()));
            var indexed = idleBrewer ? List.<MachineRecipeIndex.Entry<SolidProcessingRecipe>>of() : recipeEntries(level);
            if (isSorting()) {
                var shared = sharedItem == null ? ItemStack.EMPTY : sharedItem.recipeStack();
                FactoryInputSorting.single(lines.stream().filter(line -> line.progress == 0).map(line -> line.input).toList(),
                        stack -> indexed.stream().map(entry -> entry.holder().value())
                                .filter(recipe -> !recipe.resumeOnly() && recipe.input().ingredient().test(stack)
                                        && recipe.mold().map(ingredient -> ingredient.test(shared)).orElse(true)
                                        && recipe.reagent().map(ingredient -> ingredient.test(shared)).orElse(true))
                                .mapToInt(recipe -> recipe.input().count()).min().orElse(0));
            }
            var match = selectRecipe(indexed, stats);
            if (match != null) {
                if (enabled) {
                    var pair = LinkedProcessing.isLinked(match.signature()) ? links.lookup(indexed, match) : null;
                    var price = LinkedProcessing.Price.of(this, stats, match.holder().value(), pair);
                    int rounds = price.duration() > 1 || lines.stream().anyMatch(line -> line.progress > 0) ? 1
                            : pair == null ? stats.processingOperations(this, match.holder().value().ticks()) : Math.max(1, pair.rounds(this, stats));
                    ProcessingRounds.shared(this, rounds, () -> energyUsed, () -> advance(match, indexed, stats, price, pair != null));
                }
            } else if (bulkRecipes != null && enabled) {
                bulk = selectBulk(level);
            }
        }
        if (bulk != null && enabled) {
            var batch = bulk;
            int rounds = lines.stream().anyMatch(line -> line.progress > 0) ? 1 : stats.processingOperations(this, batch.rule().ticks());
            ProcessingRounds.shared(this, rounds, () -> energyUsed, () -> advanceBulk(batch, stats));
        }
        firstLine = (firstLine + 1) % lineCount();
        if (lines.stream().noneMatch(line -> line.progress > 0)) {
            bulkWork = false;
            activeRecipe = null;
            signature = "";
        }
    }

    private BulkBatch selectBulk(ServerLevel level) {
        var reagent = sharedItem.recipeStack();
        if (liquid.isEmpty() || reagent.isEmpty()) {
            return null;
        }
        var input = new BulkBrewingRecipe.Input(liquid.getFluid(), reagent);
        BulkBatch standard = null;
        for (var entry : bulkRecipes.entries(level)) {
            ResourceLocation id = entry.holder().id();
            if (bulkWork && !id.equals(activeRecipe)) {
                continue;
            }
            var rule = entry.holder().value();
            if (!bulkWork && (input.liquid().getAmount() < rule.batchVolume() || input.reagent().getCount() < rule.reagentCount())) {
                continue;
            }
            var output = rule.brew(input, level);
            if (output.isEmpty()) {
                continue;
            }
            var registries = level.registryAccess();
            String batchSignature = entry.signature() + input.liquid().copyWithAmount(1).save(registries) + output.save(registries);
            var batch = new BulkBatch(id, batchSignature, rule, output);
            if (bulkWork) {
                return batchSignature.equals(signature) ? batch : null;
            }
            if (rule.transformation().isPresent()) {
                return batch;
            }
            if (standard == null) {
                standard = batch;
            }
        }
        return standard;
    }

    private void advanceBulk(BulkBatch batch, MachineUpgrades.Stats stats) {
        var output = batch.output();
        if (!brewOutput.isEmpty() && !FluidStack.isSameFluidSameComponents(brewOutput.getFluid(), output)) {
            return;
        }
        var rule = batch.rule();
        int volume = rule.batchVolume();
        int available = Math.min(Math.min(liquid.getFluidAmount() / volume, brewOutput.getNeeded() / volume),
                sharedItem.getCount() / rule.reagentCount());
        int duration = stats.processingTicks(MekanismUtils.getTicks(this, rule.ticks()));
        long fee = stats.processingEnergyPerTick(this, rule.ticks(), MekanismUtils.getEnergyPerTick(this, rule.energyPerTick()));
        int paidMask = 0;
        for (int i = 0; i < lineCount(); i++) {
            var line = lines.get(i);
            if (line.progress > 0) {
                paidMask |= 1 << i;
                // A paused batch still owns one dose of the shared inputs and outlet room.
                if (line.input.sealed()) {
                    available--;
                }
            }
        }

        // Paid lanes have first claim on the shared reagent, fluid and outlet room.
        for (int pass = 0; pass < 2; pass++) {
            boolean resume = pass == 0;
            for (int offset = 0; offset < lineCount() && available > 0; offset++) {
                int index = (firstLine + offset) % lineCount();
                var line = lines.get(index);
                if (line.input.sealed() || ((paidMask & (1 << index)) != 0) != resume) {
                    continue;
                }
                if (resume) {
                    available--;
                }
                long cost = resume ? line.fee : fee;
                if (energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
                    continue;
                }
                if (!resume) {
                    available--;
                    activeRecipe = batch.id();
                    signature = batch.signature();
                    bulkWork = true;
                    line.duration = duration;
                    line.fee = fee;
                }
                energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
                energyUsed += cost;
                if (++line.progress >= line.duration) {
                    liquid.extract(volume, Action.EXECUTE, AutomationType.INTERNAL);
                    sharedItem.shrinkStack(rule.reagentCount(), Action.EXECUTE);
                    brewOutput.insert(output, Action.EXECUTE, AutomationType.INTERNAL);
                    line.clearWork();
                }
                markForSave();
            }
        }
    }

    private record BulkBatch(ResourceLocation id, String signature, BulkBrewingRecipe rule, FluidStack output) {
    }

    private MachineRecipeIndex.Entry<SolidProcessingRecipe> selectRecipe(
            List<MachineRecipeIndex.Entry<SolidProcessingRecipe>> indexed, MachineUpgrades.Stats stats) {
        if (activeRecipe != null) {
            var saved = indexed.stream().filter(entry -> entry.holder().id().equals(activeRecipe))
                    .map(entry -> {
                        if (!LinkedProcessing.isLinked(signature)) return entry.paid(signature);
                        var pair = links.lookup(indexed, entry);
                        return pair == null ? null : pair.order().paid(signature);
                    }).filter(entry -> entry != null && matchesMold(entry.holder().value())).findFirst().orElse(null);
            boolean hasWork = false;
            for (var line : lines) {
                if (line.progress == 0) {
                    continue;
                }
                if (saved == null || !saved.holder().value().input().test(line.input.recipeStack())
                        || LinkedProcessing.isLinked(signature) != (line.secondStart > 0)
                        || saved.holder().value().itemYields().isPresent()
                        && (line.sample == null || !line.sample.fitsIn(saved.holder().value().maximumOutput()))) {
                    line.clearWork();
                    markForSave();
                } else {
                    hasWork = true;
                }
            }
            if (hasWork) {
                return saved;
            }
            activeRecipe = null;
            signature = "";
        }

        for (var entry : indexed) {
            var recipe = entry.holder().value();
            if (recipe.resumeOnly() || !matchesMold(recipe) || availableSharedResource(recipe) < sharedAmountPerBatch(recipe)) {
                continue;
            }
            for (var line : lines) {
                if (!recipe.input().test(line.input.recipeStack())) continue;
                if (dev.mekenthalpy.item.CreatureCapsules.occupied(line.input.recipeStack())
                      && !MachineUpgrades.processesCreatures(this, stats)) continue;
                var pair = stats.cyclicalProcessing() && recipe.kind().hasExtraOutput() ? links.lookup(indexed, entry) : null;
                var selected = pair == null ? entry : pair.order();
                var output = selected.holder().value();
                if (pair != null && availableSharedResource(output) < sharedAmountPerBatch(output)) continue;
                boolean cycle = pair == null && stats.cyclicalProcessing() && hasFollowUp(indexed, recipe);
                if (canOutput(line, output, output.maximumOutput(), cycle, stats.byproductOverflow())) return selected;
            }
        }
        return null;
    }

    private void advance(MachineRecipeIndex.Entry<SolidProcessingRecipe> match,
                         List<MachineRecipeIndex.Entry<SolidProcessingRecipe>> indexed, MachineUpgrades.Stats stats,
                         LinkedProcessing.Price price, boolean linked) {
        var recipe = match.holder().value();
        int dose = sharedAmountPerBatch(recipe);
        int available = availableSharedResource(recipe);
        if (available < dose) {
            return;
        }
        // An in-flight single-stage recipe can outlive installation of the cycle augment. If other
        // lanes kept starting that old plan, a staggered factory might never switch to two-step processing.
        boolean switchingToLinked = !linked && stats.cyclicalProcessing() && recipe.kind().hasExtraOutput()
                && links.lookup(indexed, match) != null;
        boolean cycle = !linked && !switchingToLinked && stats.cyclicalProcessing() && !recipe.resumeOnly()
                && !match.historical() && hasFollowUp(indexed, recipe);
        boolean overflow = stats.byproductOverflow();
        var maximum = recipe.maximumOutput();
        int paidMask = 0;
        for (int i = 0; i < lineCount(); i++) {
            if (lines.get(i).progress > 0) {
                paidMask |= 1 << i;
            }
        }

        // Reserve the shared input or outlet room for paid batches before new batches advance.
        boolean finishOnly = recipe.resumeOnly() || match.historical() || switchingToLinked || linked && !stats.cyclicalProcessing();
        for (int pass = 0; pass < (finishOnly ? 1 : 2); pass++) {
            boolean resume = pass == 0;
            for (int offset = 0; offset < lineCount() && available >= dose; offset++) {
                int i = (firstLine + offset) % lineCount();
                var line = lines.get(i);
                boolean paid = (paidMask & (1 << i)) != 0;
                if (paid != resume || !recipe.input().test(line.input.recipeStack())
                      || dev.mekenthalpy.item.CreatureCapsules.occupied(line.input.recipeStack())
                      && !MachineUpgrades.processesCreatures(this, stats)) {
                    continue;
                }
                if (paid) {
                    available -= dose;
                }
                long cost = paid ? line.currentFee() : price.firstFee();
                int earned = line.progress + 1 >= (paid ? line.duration : price.duration()) ? recipe.experienceHundredths() : 0;
                var outputs = paid && recipe.itemYields().isPresent() ? line.sample : maximum;
                if (!canOutput(line, recipe, outputs, cycle, overflow)
                        || energy.extract(cost, Action.SIMULATE, AutomationType.INTERNAL) != cost) {
                    continue;
                }
                if (!paid) {
                    available -= dose;
                    line.duration = price.duration();
                    line.fee = price.firstFee();
                    line.secondStart = price.secondStart();
                    line.secondFee = price.secondFee();
                    activeRecipe = match.holder().id();
                    signature = match.signature();
                }

                energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
                energyUsed += cost;
                if (!paid && recipe.itemYields().isPresent()) {
                    line.sample = recipe.sampleOutput(getLevel().getRandom(), stats.enrichmentChance());
                    outputs = line.sample;
                }
                if (++line.progress >= line.duration) {
                    int returned = returnCount(line, recipe, outputs.primary(), cycle);
                    line.input.shrinkStack(recipe.input().count(), Action.EXECUTE);
                    recipe.reagent().ifPresent(ingredient -> sharedItem.shrinkStack(ingredient.count(), Action.EXECUTE));
                    if (returned > 0) ProcessingReturn.insert(line.input, recipe.primary().copyWithCount(returned));
                    insertOutput(line.primary, recipe.primary(), outputs.primary() - returned, Action.EXECUTE);
                    insertOutput(line.secondary, recipe.secondary().orElse(ItemStack.EMPTY), outputs.secondary(), Action.EXECUTE);
                    insertOutput(sharedOutput, recipe.sharedProduct(), outputs.shared(), Action.EXECUTE);
                    recipe.fluidInput().ifPresent(feed -> liquid.extract(feed.amount(), Action.EXECUTE, AutomationType.INTERNAL));
                    recipe.liquid().ifPresent(product -> liquid.insert(product, Action.EXECUTE, AutomationType.INTERNAL));
                    storeExperienceHundredths(earned);
                    line.clearWork();
                }
                markForSave();
            }
        }
    }

    private static int sharedAmountPerBatch(SolidProcessingRecipe recipe) {
        return recipe.reagent().map(SizedIngredient::count)
                .or(() -> recipe.fluidInput().map(SizedFluidIngredient::amount))
                .orElseGet(() -> recipe.liquid().map(FluidStack::getAmount).orElse(0));
    }

    private int availableSharedResource(SolidProcessingRecipe recipe) {
        if (recipe.reagent().isPresent()) {
            var stock = sharedItem.recipeStack();
            return recipe.reagent().orElseThrow().ingredient().test(stock) ? stock.getCount() : 0;
        }
        if (recipe.fluidInput().isPresent()) {
            var feed = recipe.fluidInput().orElseThrow();
            return feed.ingredient().test(liquid.getFluid()) ? liquid.getFluidAmount() : 0;
        }
        var output = recipe.liquid().orElse(FluidStack.EMPTY);
        if (output.isEmpty()) {
            return 0;
        }
        return liquid.isEmpty() || FluidStack.isSameFluidSameComponents(liquid.getFluid(), output)
                ? Math.max(0, liquid.getCapacity() - liquid.getFluidAmount()) : 0;
    }

    @Override
    public boolean hasCycleRoute(ServerLevel level) {
        return routes.available(recipeEntries(level));
    }

    private static boolean growsCrystal(SolidProcessingRecipe recipe) {
        return recipe.kind() == Kind.CRYSTALLIZING && recipe.fluidInput().isPresent()
                && recipe.primary().getCount() > recipe.input().count() && recipe.input().test(recipe.primary());
    }

    private static boolean canFollow(SolidProcessingRecipe first, SolidProcessingRecipe next) {
        if (first.resumeOnly() || next.resumeOnly() || first.primary().isEmpty()) return false;
        if (first == next) return growsCrystal(first);
        if (!next.input().ingredient().test(first.primary())) return false;
        return first.mold().isEmpty() || next.mold().isEmpty()
                || java.util.Arrays.stream(first.mold().get().getItems()).anyMatch(next.mold().get()::test);
    }

    private boolean hasFollowUp(List<MachineRecipeIndex.Entry<SolidProcessingRecipe>> indexed, SolidProcessingRecipe recipe) {
        return growsCrystal(recipe) || indexed.stream().map(entry -> entry.holder().value()).anyMatch(candidate -> candidate != recipe
                && !candidate.resumeOnly() && matchesMold(candidate) && candidate.input().ingredient().test(recipe.primary()));
    }

    private static int returnCount(Line line, SolidProcessingRecipe recipe, int produced, boolean cycle) {
        if (!cycle || produced == 0) return 0;
        int consumed = recipe.input().count();
        // Only identical, deterministic fluid-fed growth may feed its own recipe. Export the entire surplus.
        if (growsCrystal(recipe)) {
            return ItemStack.isSameItemSameComponents(line.input.getStack(), recipe.primary()) ? consumed : 0;
        }
        return ProcessingReturn.fits(line.input, consumed, recipe.primary().copyWithCount(produced)) ? produced : 0;
    }

    private boolean canOutput(Line line, SolidProcessingRecipe recipe, OutputCounts outputs, boolean cycle, boolean overflow) {
        int returned = returnCount(line, recipe, outputs.primary(), cycle);
        boolean primaryReady = insertOutput(line.primary, recipe.primary(), outputs.primary() - returned, Action.SIMULATE);
        return primaryReady && (overflow
                || insertOutput(line.secondary, recipe.secondary().orElse(ItemStack.EMPTY), outputs.secondary(), Action.SIMULATE)
                && insertOutput(sharedOutput, recipe.sharedProduct(), outputs.shared(), Action.SIMULATE));
    }

    private static boolean insertOutput(@Nullable OutputInventorySlot slot, ItemStack stack, int count, Action action) {
        return count == 0 || slot != null && slot.insertItem(stack.copyWithCount(count), action, AutomationType.INTERNAL).isEmpty();
    }

    private List<MachineRecipeIndex.Entry<SolidProcessingRecipe>> recipeEntries(ServerLevel level) {
        return recipes == null ? AdaptiveBrewingRecipes.entries(level) : recipes.entries(level);
    }

    private boolean acceptsMaterial(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || recipeEntries(level).stream()
                .anyMatch(entry -> !entry.holder().value().resumeOnly() && entry.holder().value().input().ingredient().test(stack));
    }

    private boolean matchesMold(SolidProcessingRecipe recipe) {
        return recipe.mold().isEmpty() || recipe.mold().orElseThrow().test(sharedItem.recipeStack());
    }

    private boolean acceptsSharedItem(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level)
                || bulkRecipes != null && bulkRecipes.entries(level).stream().anyMatch(entry -> entry.holder().value().acceptsReagent(stack, level))
                || recipeEntries(level).stream()
                .map(entry -> entry.holder().value())
                .anyMatch(recipe -> recipe.mold().or(() -> recipe.reagent().map(SizedIngredient::ingredient))
                        .filter(ingredient -> ingredient.test(stack)).isPresent());
    }

    private boolean acceptsLiquid(FluidStack stack) {
        if (!(getLevel() instanceof ServerLevel level)) {
            return true;
        }
        return bulkRecipes == null
                ? recipes.entries(level).stream().anyMatch(entry -> entry.holder().value().fluidInput().orElseThrow().ingredient().test(stack))
                : bulkRecipes.entries(level).stream().anyMatch(entry -> entry.holder().value().acceptsLiquid(stack));
    }

    public AugmentableMachineEnergy<SolidProcessorTile> energy() {
        return energy;
    }

    public long energyUsed() {
        return energyUsed;
    }

    public IExtendedFluidTank liquid() {
        return liquid;
    }

    public IExtendedFluidTank brewedLiquid() {
        return brewOutput;
    }

    public int lineCount() {
        return lines.size();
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
            if (bulkWork) {
                work.putBoolean("bulk", true);
            }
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
        activeRecipe = work.contains("recipe", Tag.TAG_STRING) ? ResourceLocation.tryParse(work.getString("recipe")) : null;
        signature = work.getString("signature");
        bulkWork = bulkRecipes != null && activeRecipe != null && work.getBoolean("bulk");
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
    public void applyInventorySlots(DataComponentInput input, List<IInventorySlot> slots, AttachedItems attached) {
        // Carried brewers predating the two pairs of bottle slots end at the last processing lane.
        if (inletContainer != null && attached.size() == upgradeTailStart()) {
            slots = slots.subList(0, attached.size());
        }
        super.applyInventorySlots(input, slots, attached);
    }

    @Override
    public IUpgradeData getUpgradeData(HolderLookup.Provider registries) {
        return new UpgradeData(saveWithoutMetadata(registries), upgradeTailStart());
    }

    @Override
    public void parseUpgradeData(HolderLookup.Provider registries, IUpgradeData data) {
        if (data instanceof UpgradeData snapshot) {
            var state = snapshot.state().copy();
            int target = upgradeTailStart();
            int source = snapshot.sharedTailStart();
            if (target >= 0 && source >= 0 && target != source) {
                for (Tag entry : state.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
                    var slot = (CompoundTag) entry;
                    int index = slot.getByte(SerializationConstants.SLOT);
                    if (index >= source) {
                        slot.putByte(SerializationConstants.SLOT, (byte) (index + target - source));
                    }
                }
            }
            loadWithComponents(state, registries);
        } else {
            super.parseUpgradeData(registries, data);
        }
    }

    @Override
    public int upgradeTailStart() {
        // The original lane indices stay fixed. Tier upgrades move only the slots after the last lane.
        var firstSharedSlot = sharedOutput == null ? inletContainer : sharedOutput;
        return firstSharedSlot == null ? -1 : getInventorySlots(null).indexOf(firstSharedSlot);
    }

    private record UpgradeData(CompoundTag state, int sharedTailStart) implements IUpgradeData {
    }

    private static final class Line {
        private final SealableInputSlot input;
        private final OutputInventorySlot primary;
        @Nullable
        private final OutputInventorySlot secondary;
        private int progress;
        private int duration;
        private long fee;
        private int secondStart;
        private long secondFee;
        private OutputCounts sample;

        private long currentFee() {
            return secondStart > 0 && progress >= secondStart ? secondFee : fee;
        }

        private Line(SealableInputSlot input, OutputInventorySlot primary, @Nullable OutputInventorySlot secondary) {
            this.input = input;
            this.primary = primary;
            this.secondary = secondary;
        }

        private void clearWork() {
            progress = 0;
            duration = 0;
            fee = 0;
            secondStart = 0;
            secondFee = 0;
            sample = null;
        }

        private CompoundTag save() {
            var tag = new CompoundTag();
            if (progress > 0) {
                tag.putInt("progress", progress);
                tag.putInt("duration", duration);
                tag.putLong("fee", fee);
                if (secondStart > 0) {
                    tag.putInt("second_start", secondStart);
                    tag.putLong("second_fee", secondFee);
                }
                if (sample != null) {
                    tag.putIntArray("item_sample", new int[]{sample.primary(), sample.secondary(), sample.shared()});
                }
            }
            return tag;
        }

        private void load(CompoundTag tag) {
            int savedProgress = tag.getInt("progress");
            int savedDuration = tag.getInt("duration");
            long savedFee = tag.getLong("fee");
            int split = tag.getInt("second_start");
            long tailFee = tag.getLong("second_fee");
            boolean valid = split == 0 ? savedDuration <= 72_000 : split > 0 && split <= 72_000 && split < savedDuration
                    && savedDuration - split <= 72_000 && tailFee > 0;
            if (valid && savedProgress > 0 && savedProgress < savedDuration && savedFee > 0) {
                secondStart = split;
                secondFee = split == 0 ? 0 : tailFee;
                progress = savedProgress;
                duration = savedDuration;
                fee = savedFee;
                int[] values = tag.getIntArray("item_sample");
                if (values.length == 3) {
                    sample = new OutputCounts(values[0], values[1], values[2]);
                }
            }
        }
    }
}
