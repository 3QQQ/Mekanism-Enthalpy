package dev.mekenthalpy.factory;

import com.mojang.authlib.GameProfile;
import dev.mekenthalpy.client.ThermalFactorySounds;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.CofhParts;
import dev.mekenthalpy.integration.thermal.MachineParts;
import dev.mekenthalpy.integration.thermal.FactoryThermalAugments;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import dev.mekenthalpy.menu.RedstoneFactoryMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.CombinedInvWrapper;
import net.minecraftforge.items.wrapper.RangedWrapper;

public final class RedstoneFactoryTile extends BlockEntity implements MenuProvider {
    public static final int XP_CAPACITY = 100_000;
    private static final int STOCK_AUGMENT_STORAGE = 9;

    private final Variant variant = ((RedstoneFactoryBlock) getBlockState().getBlock()).variant();
    private final int lines = variant.lines();
    private final FactoryFluidStorage fluidStorage = variant.hasFluidTanks() ? new FactoryFluidStorage(this) : null;
    private boolean sortingNeeded = true;
    private final ItemStackHandler items = new ItemStackHandler(variant.inventorySize()) {
        @Override
        protected void onContentsChanged(int slot) {
            factoryInputsChanged();
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot >= 0 && slot < variant.feedSlots() && ThermalEndpoints.isSlotSeal(getStackInSlot(slot))) {
                return ItemStack.EMPTY;
            }
            return super.extractItem(slot, amount, simulate);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot >= variant.feedSlots() || !ThermalEndpoints.available()
                    || ThermalEndpoints.isSlotSeal(stack) || ThermalEndpoints.isSlotSeal(getStackInSlot(slot))) {
                return false;
            }
            if (variant.feedRows() > 1) {
                // Thermal's multislot feed accepts distinct materials in one lane.
                for (int other = slot % lines; other < variant.feedSlots(); other += lines) {
                    if (other != slot && ItemStack.isSameItem(stack, getStackInSlot(other))) {
                        return false;
                    }
                }
            }
            return RedstoneFactoryThermal.validFeed(variant, stack);
        }
    };
    private final ItemStackHandler chargeInventory = new ItemStackHandler(1) {
        @Override public int getSlotLimit(int slot) { return 1; }

        @Override public boolean isItemValid(int slot, ItemStack stack) { return acceptsChargeItem(stack); }

        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final FactoryEnergy buffer = FactoryEnergy.create(variant.capacity());
    private final IEnergyStorage battery = new IEnergyStorage() {
        @Override public int getEnergyStored() { return buffer.stored(); }
        @Override public int getMaxEnergyStored() { return energyCapacity(); }
        @Override public boolean canReceive() { return true; }
        @Override public boolean canExtract() { return false; }
        @Override public int extractEnergy(int amount, boolean simulate) { return 0; }

        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            int capacity = energyCapacity();
            int accepted = Math.min(Math.max(0, amount), Math.max(0, capacity - buffer.stored()));
            if (!simulate && accepted > 0) {
                int received = buffer.receive(accepted, capacity);
                if (received > 0) {
                    setChanged();
                }
                return received;
            }
            return accepted;
        }
    };
    private final Work[] work = new Work[lines];
    private final Heat[] heat = variant.process() == RedstoneFactoryBlock.Process.MELTING ? new Heat[lines] : null;
    private final FactoryControls controls = new FactoryControls();
    private final SimpleContainer stockAugments = new SimpleContainer(STOCK_AUGMENT_STORAGE);
    private FactoryThermalAugments thermalAugments;
    private int currentUse;
    private int maximumUse;
    private final SharedCatalystStock catalysts = variant.hasCatalyst()
            ? new SharedCatalystStock(variant, this::validCatalyst, this::reservedCatalysts, this::factoryInputsChanged) : null;

    private LazyOptional<IItemHandler> full = LazyOptional.of(this::combinedInventory);
    private LazyOptional<IItemHandler> input = itemInputPort();
    private LazyOptional<IItemHandler> output = itemOutputPort();
    private LazyOptional<IEnergyStorage> power = LazyOptional.of(() -> battery);
    private LazyOptional<IFluidHandler> fluidInput = LazyOptional.empty();
    private LazyOptional<IFluidHandler> fluidOutput = LazyOptional.empty();
    private LazyOptional<IFluidHandler> fluidBoth = LazyOptional.empty();
    private int xp;
    private int firstLine;
    private GameProfile owner;
    private int accessMode;

    public RedstoneFactoryTile(BlockPos pos, BlockState state) {
        super(((RedstoneFactoryBlock) state.getBlock()).variant().tileType(), pos, state);
        openFluidPorts();
        stockAugments.addListener(inventory -> {
            refreshThermalAugments();
            setChanged();
        });
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RedstoneFactoryTile factory) {
        if (!ThermalEndpoints.available()) {
            return;
        }
        factory.refillCatalysts();
        if (factory.fluidStorage != null) {
            factory.fluidStorage.exchangeContainers();
        }
        var parts = MachineParts.get(factory);
        if (parts != null) {
            parts.tickThermalUpgrades();
        }
        double speed = (parts == null ? 1 : parts.speedMultiplier()) * (factory.thermalAugments == null ? 1 : factory.thermalAugments.rate());
        double efficiency = parts == null ? 1 : parts.factoryEnergyMultiplier();
        int rate = Math.max(1, (int) Math.min(Integer.MAX_VALUE, Math.ceil(RedstoneFactoryThermal.basePower(factory.variant) * speed)));
        factory.maximumUse = (int) Math.min(Integer.MAX_VALUE, (long) rate * factory.lines);
        factory.controls.setSignal(level.getBestNeighborSignal(pos));
        boolean active = false;
        int before = factory.energy();
        boolean running = factory.controls.permitWork();
        if (running) {
            FactoryTransfers.tick(factory, level, state.getValue(BlockStateProperties.HORIZONTAL_FACING),
                    factory.input.orElse(null), factory.output.orElse(null));
        }
        factory.sortInputs();
        if (running) {
            for (int offset = 0; offset < factory.lines; offset++) {
                active |= factory.process((factory.firstLine + offset) % factory.lines, rate, efficiency);
            }
            factory.firstLine = (factory.firstLine + 1) % factory.lines;
        }
        factory.currentUse = before - factory.energy();
        factory.chargeFromItem();
        boolean muffled = parts != null && parts.isMuffled();
        if (state.getValue(BlockStateProperties.LIT) != active || state.getValue(RedstoneFactoryBlock.MUFFLED) != muffled) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, active).setValue(RedstoneFactoryBlock.MUFFLED, muffled),
                    Block.UPDATE_CLIENTS);
        }
    }

    public static void tickClient(Level level, BlockPos pos, BlockState state, RedstoneFactoryTile factory) {
        if (state.getValue(BlockStateProperties.LIT) && !state.getValue(RedstoneFactoryBlock.MUFFLED) && ThermalEndpoints.available()) {
            ThermalFactorySounds.play(factory);
        }
    }

    void factoryInputsChanged() {
        sortingNeeded = true;
        setChanged();
    }

    private void sortInputs() {
        if (!controls.sorting() || !sortingNeeded || variant.feedRows() == 0) {
            return;
        }
        var catalyst = catalysts == null ? ItemStack.EMPTY : catalysts.recipeStack();
        var fluid = fluidStorage == null ? FluidStack.EMPTY : fluidStorage.suppliedInput();
        var properties = thermalAugments == null ? null : thermalAugments.recipe();
        FactoryInputSorting.sort(items, lines, variant.feedRows(), lane -> work[lane] == null && !hasSealedInput(lane),
                feed -> RedstoneFactoryThermal.find(variant, feed, catalyst, fluid, properties, thermalAugments != null && thermalAugments.specialized(variant)), this::canSortTo);
        sortingNeeded = false;
    }

    private boolean hasSealedInput(int lane) {
        for (int slot = lane; slot < variant.feedSlots(); slot += lines) {
            if (ThermalEndpoints.isSlotSeal(items.getStackInSlot(slot))) {
                return true;
            }
        }
        return false;
    }

    private boolean canSortTo(int lane, ThermalFactoryPlan recipe) {
        var guaranteed = recipe.products().stream().filter(product -> product.chance() >= 1)
                .map(product -> product.stack().copyWithCount((int) product.chance() * product.stack().getCount())).toList();
        return prepareOutput(lane, guaranteed, canDiscardOverflow()) != null;
    }

    private boolean process(int lane, int rate, double efficiency) {
        boolean active = false;
        for (int operation = 0; operation < dev.mekenthalpy.integration.thermal.MekProcessing.operationsLimit() && rate > 0; operation++) {
            int remaining = processBatch(lane, rate, efficiency);
            if (remaining < 0) {
                break;
            }
            active = true;
            rate = remaining;
        }
        return active;
    }

    // Work budget is in undiscounted Thermal recipe units. Recheck outputs, fluid and catalyst for every batch.
    private int processBatch(int lane, int rate, double efficiency) {
        var feed = laneInputs(lane);
        var current = work[lane];
        boolean legacy = current != null && !current.sharedCatalyst();
        int oldSlot = variant.feedSlots() + lane;
        ItemStack catalyst = ItemStack.EMPTY;
        if (catalysts != null) {
            if (legacy) {
                catalyst = ThermalEndpoints.recipeInput(items.getStackInSlot(oldSlot));
            } else if (current != null) {
                catalyst = current.catalyst();
            } else {
                if (catalysts.size() > 0 && catalysts.available() == 0) {
                    return -1;
                }
                catalyst = catalysts.recipeStack();
            }
        }
        FluidStack fluid = fluidStorage == null ? FluidStack.EMPTY
                : current == null ? fluidStorage.inputForNewBatch() : current.identity().requiredFluid();
        var identity = RedstoneFactoryThermal.find(variant, feed, catalyst, fluid, null);
        if (current != null && (identity == null || !current.matchesInputs(feed)
                || legacy && !ItemStack.isSameItemSameTags(current.catalyst(), catalyst) || !current.identity().matches(identity))) {
            work[lane] = null;
            factoryInputsChanged();
            return -1;
        }
        if (identity == null || !identity.hasInputs(feed) || energy() == 0 && (current == null || current.paid() < current.cost())) {
            return -1;
        }
        if (current == null) {
            var plan = thermalAugments == null ? identity
                    : RedstoneFactoryThermal.find(variant, feed, catalyst, fluid, thermalAugments.recipe(), thermalAugments.specialized(variant));
            if (plan == null || !plan.hasInputFluid(fluid)
                    || plan.sharedIngredientCount() > 0 && catalysts.available() < plan.sharedIngredientCount()) {
                return -1;
            }
            int cost = Math.max(1, (int) Math.ceil(plan.energy() / efficiency));
            if (variant.process() == RedstoneFactoryBlock.Process.MELTING) {
                var warm = heat[lane];
                if (warm != null && specialized() && warm.applies(level.getGameTime(), feed.get(0), identity)) {
                    cost = (int) ((cost * 3L + 3) / 4);
                }
                // The renewable fuel floor is always the last adjustment, after heat recovery and energy upgrades.
                long floor = RedstoneFactoryThermal.minimumMeltingCost(feed.get(0), plan);
                if (floor > Integer.MAX_VALUE) {
                    return -1;
                }
                cost = Math.max(cost, (int) floor);
                if (cost > plan.energy()) {
                    // Keep the original identity for matching. A discounted Thermal recipe may itself
                    // cost less than its fuel output, so persist the safe budget and retain the FE/t cap.
                    plan = new ThermalFactoryPlan(plan.inputCounts(), plan.products(), cost, plan.xp(),
                            plan.fluid(), plan.sharedIngredientCount());
                }
            }
            work[lane] = current = sample(feed, catalyst, plan, identity, cost, 0, true);
            if (heat != null) {
                heat[lane] = null;
            }
            setChanged();
        }
        var recipe = current.plan();
        if (fluidStorage != null && !recipe.hasInputFluid(fluidStorage.suppliedInput())) {
            return -1;
        }
        int sharedNeeded = Math.max(current.sharedItemUse(), recipe.sharedIngredientCount());
        if (current.sharedCatalyst() && sharedNeeded > 0
                && (!catalysts.matches(current.catalyst()) || catalysts.size() < sharedNeeded)) {
            // Replenishing the stock or returning the mold resumes the paid batch.
            return -1;
        }
        var products = current.outputs();
        int retained = current.retainSeed() && FactorySpecialization.recoverSeed(feed.get(0)) ? 1 : 0;
        ItemStack followUp = ItemStack.EMPTY;
        if (current.cycleInput() && !products.isEmpty() && !feed.isEmpty()) {
            if (variant.process() == RedstoneFactoryBlock.Process.INSOLATING && retained == 0) {
                // Replant only from this harvest, never by withdrawing from previously stored output.
                var harvest = products.stream().map(ItemStack::copy).toList();
                int seeds = recipe.inputCounts().get(0);
                if (takeReturnedInput(harvest, feed.get(0), seeds)) {
                    products = harvest;
                    retained = seeds;
                }
            } else if (canRepeat(feed, current, products.get(0))) {
                followUp = products.get(0).copy();
                products = products.subList(1, products.size());
            }
        }
        var result = prepareOutput(lane, products, current.overflow() && canDiscardOverflow() && followUp.isEmpty());
        if (result == null) {
            return -1;
        }

        var fluidOutputs = recipe.fluid() == null ? List.<FluidStack>of() : fluidStorage.prepareOutputs(recipe.fluid().outputs());
        if (fluidOutputs == null) {
            return -1;
        }
        int paid = current.paid();
        int discountedRate = Math.max(1, (int) ((rate * (long) current.cost() + recipe.energy() - 1) / recipe.energy()));
        int debit = Math.min(Math.min(discountedRate, energy()), current.cost() - paid);
        buffer.debit(debit);
        if (paid + debit < current.cost()) {
            work[lane] = new Work(current.inputs(), current.catalyst(), recipe, current.outputs(), current.cost(),
                    paid + debit, current.sharedItemUse(), current.sharedCatalyst(), current.cycleInput(),
                    current.retainSeed(), current.overflow(), current.identity());
        } else {
            if (recipe.fluid() != null) {
                fluidStorage.finish(recipe.fluid(), fluidOutputs);
            }
            for (int row = 0; row < feed.size(); row++) {
                int count = recipe.inputCounts().get(row);
                if (count > 0) {
                    var stack = feed.get(row);
                    int left = stack.getCount() - count + (row == 0 ? Math.min(count, retained) : 0);
                    if (row == 0 && !followUp.isEmpty()) {
                        items.setStackInSlot(lane, followUp);
                    } else if (left != stack.getCount()) {
                        items.setStackInSlot(row * lines + lane, stack.copyWithCount(left));
                    }
                }
            }
            if (current.sharedItemUse() > 0) {
                if (current.sharedCatalyst()) {
                    catalysts.settle(current.sharedItemUse(), variant.supportsCatalyst(), level.random);
                } else {
                    var remaining = catalyst.copy();
                    if (!remaining.isDamageableItem() || remaining.hurt(1, level.random, null)) {
                        remaining.shrink(1);
                    }
                    items.setStackInSlot(oldSlot, remaining.isEmpty() ? ItemStack.EMPTY : remaining);
                }
            }
            for (int index = 0; index < result.size(); index++) {
                items.setStackInSlot(variant.outputStart(lane) + index, result.get(index));
            }
            float recipeXp = Math.min(XP_CAPACITY, recipe.xp());
            int baseXp = (int) recipeXp;
            int earned = level.random.nextFloat() < recipeXp - baseXp ? baseXp + 1 : baseXp;
            xp = (int) Math.min(XP_CAPACITY, (long) xp + earned);
            if (heat != null && specialized()) {
                heat[lane] = new Heat(feed.get(0).copyWithCount(1), identity, level.getGameTime() + Heat.DURATION);
            }
            work[lane] = null;
            sortingNeeded = true;
        }
        setChanged();
        if (work[lane] != null || rate < recipe.energy()) {
            return 0;
        }
        long workSpent = (debit * (long) recipe.energy() + current.cost() - 1) / current.cost();
        return (int) Math.max(0, rate - workSpent);
    }

    long reservedFluidInput() {
        long total = 0;
        for (var job : work) {
            if (job != null) {
                total += job.plan().requiredFluid().getAmount();
            }
        }
        return total;
    }

    public FactoryFluidStorage fluidStorage() { return fluidStorage; }

    public FluidStack availableInputFluid() {
        return fluidStorage == null ? FluidStack.EMPTY : fluidStorage.inputForNewBatch();
    }

    public boolean isLaneIdle(int lane) {
        return work[lane] == null;
    }

    public void receiveOriginalFluids(List<FluidStack> fluids) {
        if (fluidStorage != null) {
            fluidStorage.receiveOriginal(fluids);
        }
    }

    private String fluidStorageKey() {
        return variant.process() == RedstoneFactoryBlock.Process.REFINING ? "refinery" : "fluids";
    }

    private int reservedCatalysts() {
        int count = 0;
        for (var job : work) {
            if (job != null && job.sharedCatalyst() && job.sharedItemUse() > 0 && catalysts.matches(job.catalyst())) {
                count += job.sharedItemUse();
            }
        }
        return count;
    }

    public void refillCatalysts() {
        if (catalysts == null) {
            return;
        }
        for (int lane = 0; lane < lines; lane++) {
            var job = work[lane];
            if (job != null && !job.sharedCatalyst()) {
                continue;
            }
            int slot = variant.feedSlots() + lane;
            ItemStack saved = items.getStackInSlot(slot);
            if (!saved.isEmpty()) {
                ItemStack remaining = catalysts.insertItem(0, saved.copy(), false);
                if (remaining.getCount() < saved.getCount()) {
                    items.setStackInSlot(slot, remaining);
                }
            }
        }
    }

    public boolean validCatalyst(ItemStack stack) {
        return catalysts != null && !stack.isEmpty() && ThermalEndpoints.available()
                && RedstoneFactoryThermal.validCatalyst(variant, stack);
    }

    public ItemStack catalystDisplay() {
        return catalysts == null ? ItemStack.EMPTY : catalysts.displayStack().copyWithCount(1);
    }

    public int catalystCount() {
        return catalysts == null ? 0 : catalysts.size();
    }

    public int catalystAvailable() {
        return catalysts == null ? 0 : catalysts.available();
    }

    public ItemStack insertCatalyst(ItemStack stack, boolean simulate) {
        return catalysts == null ? stack : catalysts.insertManually(stack, simulate);
    }

    public ItemStack extractCatalyst(int count, boolean simulate) {
        return catalysts == null ? ItemStack.EMPTY : catalysts.extractManually(count, simulate);
    }

    private List<ItemStack> laneInputs(int lane) {
        var feed = new ArrayList<ItemStack>(variant.feedRows());
        for (int row = 0; row < variant.feedRows(); row++) {
            feed.add(ThermalEndpoints.recipeInput(items.getStackInSlot(row * lines + lane)));
        }
        return feed;
    }

    private Work sample(List<ItemStack> feed, ItemStack catalyst, ThermalFactoryPlan recipe, ThermalFactoryPlan identity,
                        int cost, int paid, boolean sharedCatalyst) {
        int sharedItemUse = variant.hasCatalyst() ? RedstoneFactoryThermal.sampleSharedItemUse(variant, feed, catalyst,
                recipe, thermalAugments == null ? null : thermalAugments.recipe()) : 0;
        boolean cycleInput = FactorySpecialization.supportsCycle(variant) && thermalAugments != null && thermalAugments.cyclesInputs();
        boolean retainSeed = variant.process() == RedstoneFactoryBlock.Process.INSOLATING && specialized()
                && FactorySpecialization.recoverSeed(feed.get(0));
        return new Work(feed.stream().map(stack -> stack.copyWithCount(1)).toList(),
                catalyst.copyWithCount(1), recipe, recipe.sample(level.random), cost, paid,
                sharedItemUse, sharedCatalyst, cycleInput, retainSeed, canDiscardOverflow(), identity);
    }

    private boolean specialized() {
        return thermalAugments != null && thermalAugments.specialized(variant);
    }

    private boolean canDiscardOverflow() {
        return thermalAugments != null && thermalAugments.voidOverflow() && FactorySpecialization.supportsOverflow(variant);
    }

    private boolean canRepeat(List<ItemStack> feed, Work current, ItemStack product) {
        if (variant.process() == RedstoneFactoryBlock.Process.INSOLATING || !FactorySpecialization.supportsCycle(variant)
                || product.isEmpty() || product.getCount() > product.getMaxStackSize() || current.plan().products().isEmpty()
                || !ItemStack.isSameItemSameTags(product, current.plan().products().get(0).stack())
                || feed.get(0).getCount() != current.plan().inputCounts().get(0)
                || ItemStack.isSameItemSameTags(feed.get(0), product)) {
            return false;
        }
        var next = new ArrayList<>(feed);
        next.set(0, product);
        for (int i = 1; i < next.size(); i++) {
            if (current.plan().inputCounts().get(i) > 0 || !next.get(i).isEmpty()) {
                return false;
            }
        }
        var plan = RedstoneFactoryThermal.find(variant, next, current.catalyst(), current.identity().requiredFluid(), null);
        return plan != null && plan.hasInputs(next);
    }

    private List<ItemStack> prepareOutput(int lane, List<ItemStack> products, boolean overflow) {
        var slots = new ArrayList<ItemStack>(variant.outputsPerLine());
        for (int index = 0; index < variant.outputsPerLine(); index++) {
            slots.add(items.getStackInSlot(variant.outputStart(lane) + index).copy());
        }
        for (int index = 0; index < products.size(); index++) {
            var product = products.get(index);
            int remaining = product.getCount();
            for (var target : slots) {
                if (!target.isEmpty() && ItemStack.isSameItemSameTags(target, product)) {
                    int moved = Math.min(remaining, Math.max(0, target.getMaxStackSize() - target.getCount()));
                    target.grow(moved);
                    remaining -= moved;
                }
            }
            if (remaining > 0) {
                int empty = slots.indexOf(ItemStack.EMPTY);
                if (empty < 0) {
                    // Only an explicitly installed Auxiliary Cactus may discard the excess of a new secondary.
                    // A refinery has two primary fluid products and one optional residue item.
                    if (overflow && (index > 0 || variant.process() == RedstoneFactoryBlock.Process.REFINING)) {
                        continue;
                    }
                    return null;
                }
                slots.set(empty, product.copyWithCount(remaining));
            }
        }
        return slots;
    }

    private static boolean takeReturnedInput(List<ItemStack> outputs, ItemStack input, int count) {
        for (var output : outputs) {
            if (ItemStack.isSameItemSameTags(output, input) && output.getCount() >= count) {
                output.shrink(count);
                return true;
            }
        }
        return false;
    }

    public void acceptTransfer(ItemStack first, ItemStack catalyst, List<ItemStack> results, int stored, int experience, GameProfile profile, int access,
                               ThermalFactoryPlan plan, int paid, CompoundTag partsTag) {
        acceptTransfer(List.of(first), catalyst, results, stored, experience, profile, access, plan, paid, partsTag);
    }

    public void acceptTransfer(List<ItemStack> feed, ItemStack catalyst, List<ItemStack> results, int stored, int experience, GameProfile profile, int access,
                               ThermalFactoryPlan plan, int paid, CompoundTag partsTag) {
        acceptTransfer(feed, catalyst, results, stored, experience, profile, access, plan, plan, paid, partsTag);
    }

    public void acceptTransfer(List<ItemStack> feed, ItemStack catalyst, List<ItemStack> results, int stored, int experience,
                               GameProfile profile, int access, ThermalFactoryPlan plan, ThermalFactoryPlan identity, int paid,
                               CompoundTag partsTag) {
        for (int row = 0; row < feed.size(); row++) {
            items.setStackInSlot(row * lines, feed.get(row));
        }
        if (catalysts != null) {
            catalysts.setStackInSlot(0, catalyst.copy());
        }
        for (int index = 0; index < results.size(); index++) {
            items.setStackInSlot(variant.outputStart(0) + index, results.get(index));
        }
        xp = experience;
        owner = profile != null && profile.getId() != null ? profile : null;
        accessMode = access;
        if (paid > 0) {
            work[0] = sample(laneInputs(0), ThermalEndpoints.recipeInput(catalyst), plan, identity, plan.energy(), paid, true);
        }
        var parts = MachineParts.get(this);
        if (parts != null && partsTag != null) {
            parts.readUpgradeSnapshot(partsTag);
        }
        buffer.restore(stored, energyCapacity());
        setChanged();
    }

    public int energy() { return buffer.stored(); }
    public int energyCapacity() {
        return energyCapacityWithMekMultiplier(mekEnergyMultiplier());
    }

    public int energyCapacityWithMekMultiplier(double mekMultiplier) {
        return capacityWith(mekMultiplier, thermalAugments);
    }

    private int capacityWith(double mekMultiplier, FactoryThermalAugments augments) {
        double stock = augments == null ? 1 : augments.storage();
        return (int) Math.min(Integer.MAX_VALUE, variant.capacity() * mekMultiplier * stock);
    }

    private double mekEnergyMultiplier() {
        var parts = MachineParts.get(this);
        return parts == null ? 1 : parts.factoryEnergyMultiplier();
    }

    private int energyTransfer() {
        return (int) Math.min(Integer.MAX_VALUE, variant.capacity() * mekEnergyMultiplier()
                * (thermalAugments == null ? 1 : thermalAugments.transfer()));
    }

    public static boolean acceptsChargeItem(ItemStack stack) {
        return !stack.isEmpty() && chargeSource(stack).isPresent();
    }

    private static LazyOptional<? extends IEnergyStorage> chargeSource(ItemStack stack) {
        var forge = stack.getCapability(ForgeCapabilities.ENERGY);
        return forge.isPresent() || !ThermalEndpoints.available() ? forge : CofhParts.nativeItemEnergy(stack);
    }

    public ItemStackHandler chargeInventory() { return chargeInventory; }

    private void chargeFromItem() {
        var cell = chargeInventory.getStackInSlot(0);
        if (cell.isEmpty()) {
            return;
        }
        int room = battery.receiveEnergy(energyTransfer(), true);
        if (room > 0) {
            chargeSource(cell).ifPresent(source -> {
                if (source.canExtract()) {
                    int received = source.extractEnergy(room, false);
                    if (received > 0) {
                        battery.receiveEnergy(received, false);
                    }
                }
            });
        }
    }

    public FactoryControls controls() { return controls; }
    public Direction facing() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    public GameProfile owner() { return owner; }
    public int accessMode() { return accessMode; }
    public int currentUse() { return currentUse; }
    public int maximumUse() { return maximumUse; }
    public int efficiency() {
        double recipe = thermalAugments == null ? 1 : Math.max(.001, thermalAugments.recipe().getEnergyMod());
        return (int) Math.min(Integer.MAX_VALUE, 1000 * mekEnergyMultiplier() / recipe);
    }

    public void assignOwner(GameProfile profile) {
        if (profile == null || profile.getId() == null) {
            return;
        }
        // Older factories can carry CoFH's non-zero, unclaimed profile. Only assign it on placement
        // or a successful installation. Opening an existing public machine must never transfer it.
        if (owner != null && !owner.getId().equals(new java.util.UUID(0, 0))
                && !(accessMode == 0 && ThermalEndpoints.available() && RedstoneFactoryThermal.isUnclaimed(owner))) {
            return;
        }
        owner = profile;
        setChanged();
    }

    public int stockAugmentSlots() {
        return ThermalEndpoints.available() ? FactoryThermalAugments.configuredSlots() : 0;
    }

    public SimpleContainer stockAugments() {
        return stockAugments;
    }

    public boolean canModifyAugment(int slot, ItemStack replacement) {
        if (slot < 0 || slot >= stockAugmentSlots()) {
            return false;
        }
        var proposed = activeAugments();
        var previous = proposed.set(slot, ItemStack.EMPTY);
        if (!replacement.isEmpty() && !FactoryThermalAugments.accepts(variant, replacement, proposed)) {
            return false;
        }
        if (replacement.isEmpty() && previous.isEmpty()) {
            return true;
        }
        proposed.set(slot, replacement);
        var attributes = FactoryThermalAugments.evaluate(proposed);
        return energy() <= capacityWith(mekEnergyMultiplier(), attributes)
                && (fluidStorage == null || fluidStorage.fits(attributes.fluidStorage()));
    }

    public void loadStockAugments(List<ItemStack> installed) {
        for (int i = 0; i < installed.size() && i < STOCK_AUGMENT_STORAGE; i++) {
            stockAugments.setItem(i, installed.get(i).copy());
        }
    }

    private List<ItemStack> activeAugments() {
        int count = stockAugmentSlots();
        var items = new ArrayList<ItemStack>(count);
        for (int i = 0; i < count; i++) {
            items.add(stockAugments.getItem(i));
        }
        return items;
    }

    private void refreshThermalAugments() {
        var items = activeAugments();
        thermalAugments = items.stream().allMatch(ItemStack::isEmpty) ? null : FactoryThermalAugments.evaluate(items);
        sortingNeeded = true;
        if (fluidStorage != null) {
            fluidStorage.resize(thermalAugments == null ? 1 : thermalAugments.fluidStorage());
        }
    }

    public boolean changeControls(Player player, int button) {
        if (player.isSpectator() || !canAccess(player)) {
            return false;
        }
        if (button >= FactoryControls.REDSTONE_BUTTON && button < FactoryControls.SECURITY_BUTTON) {
            controls.setRedstone(button - FactoryControls.REDSTONE_BUTTON);
        } else if (button >= FactoryControls.SECURITY_BUTTON && button < FactoryControls.SIDE_BUTTON) {
            if (owner == null || !owner.getId().equals(player.getUUID())) {
                return false;
            }
            accessMode = button - FactoryControls.SECURITY_BUTTON;
        } else if (button >= FactoryControls.SIDE_BUTTON && button < FactoryControls.CLEAR_SIDES_BUTTON) {
            int index = button - FactoryControls.SIDE_BUTTON;
            controls.setSide(index / FactoryControls.SIDE_MODES, index % FactoryControls.SIDE_MODES);
            onPortConfigurationChanged();
        } else if (button == FactoryControls.CLEAR_SIDES_BUTTON) {
            controls.clearSides();
            onPortConfigurationChanged();
        } else if (button >= FactoryControls.TRANSFER_BUTTON && button < FactoryControls.CLEAR_ENERGY_BUTTON) {
            controls.setTransfer(button - FactoryControls.TRANSFER_BUTTON);
        } else if (button == FactoryControls.CLEAR_ENERGY_BUTTON) {
            buffer.restore(0, energyCapacity());
        } else if (variant.feedRows() > 0
                && (button == FactoryControls.SORTING_OFF_BUTTON || button == FactoryControls.SORTING_ON_BUTTON)) {
            controls.setSorting(button == FactoryControls.SORTING_ON_BUTTON);
            sortingNeeded = true;
        } else {
            return false;
        }
        setChanged();
        return true;
    }

    private void onPortConfigurationChanged() {
        refreshPorts();
        if (level != null) {
            level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        }
    }

    private void refreshPorts() {
        closeFluidPorts();
        openFluidPorts();
        full.invalidate();
        input.invalidate();
        output.invalidate();
        full = LazyOptional.of(this::combinedInventory);
        input = itemInputPort();
        output = itemOutputPort();
    }

    public void refillOutputRows(int visibleRows) {
        int outputSlots = variant.outputsPerLine();
        if (visibleRows >= outputSlots) {
            return;
        }
        for (int lane = 0; lane < lines; lane++) {
            int start = variant.outputStart(lane);
            int queued = visibleRows;
            for (int row = 0; row < visibleRows; row++) {
                if (!items.getStackInSlot(start + row).isEmpty()) {
                    continue;
                }
                while (queued < outputSlots && items.getStackInSlot(start + queued).isEmpty()) {
                    queued++;
                }
                if (queued == outputSlots) {
                    break;
                }
                ItemStack next = items.getStackInSlot(start + queued);
                items.setStackInSlot(start + queued, ItemStack.EMPTY);
                items.setStackInSlot(start + row, next);
                queued++;
            }
        }
    }
    public int xp() { return xp; }
    public int paid(int lane) { return work[lane] == null ? 0 : work[lane].paid(); }
    public Variant variant() { return variant; }

    public CompoundTag snapshotForUpgrade(CompoundTag saved, Variant destination) {
        var snapshot = saved.copy();
        var inventory = snapshot.getCompound("items");
        inventory.putInt("Size", destination.inventorySize());
        var stacks = inventory.getList("Items", Tag.TAG_COMPOUND);
        for (int i = 0; i < stacks.size(); i++) {
            var stack = stacks.getCompound(i);
            int slot = stack.getInt("Slot");
            if (slot >= variant.inputSlots()) {
                stack.putInt("Slot", slot + destination.inputSlots() - variant.inputSlots());
            } else if (slot >= lines) {
                stack.putInt("Slot", slot / lines * destination.lines() + slot % lines);
            }
        }
        return snapshot;
    }

    public boolean canAccess(Player player) {
        if (accessMode == 0 || owner == null) {
            return true;
        }
        return ThermalEndpoints.available() ? RedstoneFactoryThermal.canAccess(accessMode, owner, player) : owner.getId().equals(player.getUUID());
    }

    public boolean claimXp(Player player) {
        if (xp <= 0 || !canAccess(player)) {
            return false;
        }
        int experience = xp;
        xp = 0;
        setChanged();
        player.giveExperiencePoints(experience);
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("items", items.serializeNBT());
        tag.put("controls", controls.save());
        if (!stockAugments.isEmpty()) {
            var stacks = NonNullList.withSize(STOCK_AUGMENT_STORAGE, ItemStack.EMPTY);
            for (int i = 0; i < stacks.size(); i++) {
                stacks.set(i, stockAugments.getItem(i));
            }
            tag.put("thermal_augments", ContainerHelper.saveAllItems(new CompoundTag(), stacks));
        }
        if (catalysts != null && catalysts.size() > 0) {
            tag.put("catalyst_stock", catalysts.serializeNBT());
        }
        if (fluidStorage != null) {
            tag.put(fluidStorageKey(), fluidStorage.save());
        }
        tag.putInt("energy", energy());
        var chargeItem = chargeInventory.getStackInSlot(0);
        if (!chargeItem.isEmpty()) {
            tag.put("charge_item", chargeItem.save(new CompoundTag()));
        }
        tag.putInt("xp", xp);
        var lanes = new ListTag();
        for (var job : work) {
            lanes.add(job == null ? new CompoundTag() : job.save());
        }
        tag.put("paid_work", lanes);
        if (heat != null) {
            var residual = new ListTag();
            for (var retained : heat) {
                residual.add(retained == null ? new CompoundTag() : retained.save());
            }
            tag.put("residual_heat", residual);
        }
        if (owner != null) {
            var identity = new CompoundTag();
            identity.putUUID("uuid", owner.getId());
            identity.putString("name", owner.getName() == null ? "" : owner.getName());
            identity.putInt("mode", accessMode);
            tag.put("owner", identity);
        }
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        var savedItems = tag.getCompound("items").copy();
        savedItems.putInt("Size", variant.inventorySize());
        items.deserializeNBT(savedItems);
        chargeInventory.setStackInSlot(0, ItemStack.of(tag.getCompound("charge_item")));
        if (catalysts != null) {
            catalysts.deserializeNBT(tag.getCompound("catalyst_stock"));
        }
        controls.load(tag.getCompound("controls"));
        sortingNeeded = true;
        var savedAugments = NonNullList.withSize(STOCK_AUGMENT_STORAGE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag.getCompound("thermal_augments"), savedAugments);
        loadStockAugments(savedAugments);
        if (fluidStorage != null) {
            fluidStorage.load(tag.getCompound(fluidStorageKey()));
        }
        int capacity = energyCapacity();
        buffer.restore(Math.max(0, Math.min(capacity, tag.getInt("energy"))), capacity);
        refreshPorts();
        xp = Math.max(0, Math.min(XP_CAPACITY, tag.getInt("xp")));
        var lanes = tag.getList("paid_work", Tag.TAG_COMPOUND);
        for (int i = 0; i < lines; i++) {
            work[i] = Work.load(lanes.getCompound(i), variant);
        }
        if (heat != null) {
            var residual = tag.getList("residual_heat", Tag.TAG_COMPOUND);
            for (int lane = 0; lane < lines; lane++) {
                heat[lane] = Heat.load(residual.getCompound(lane), variant);
            }
        }
        var identity = tag.getCompound("owner");
        owner = identity.hasUUID("uuid") ? new GameProfile(identity.getUUID("uuid"), identity.getString("name")) : null;
        accessMode = identity.getInt("mode");
    }

    private LazyOptional<IItemHandler> itemInputPort() {
        return variant.inputSlots() == 0 ? LazyOptional.empty() : LazyOptional.of(this::inputInventory);
    }

    private LazyOptional<IItemHandler> itemOutputPort() {
        return variant.outputsPerLine() == 0 ? LazyOptional.empty()
                : LazyOptional.of(() -> new RangedWrapper(items, variant.inputSlots(), variant.inventorySize()));
    }

    boolean admitsFluid(FluidStack stack) {
        return thermalAugments == null || thermalAugments.fluidFilter().test(stack);
    }

    // Only wrap capability traffic. Cursor clicks, existing work, internal sorting and withdrawal stay independent.
    private IItemHandlerModifiable inbound(IItemHandlerModifiable delegate) {
        return new IItemHandlerModifiable() {
            private boolean allowed(ItemStack stack) {
                return thermalAugments == null || thermalAugments.itemFilter().test(stack);
            }
            @Override public int getSlots() { return delegate.getSlots(); }
            @Override public int getSlotLimit(int slot) { return delegate.getSlotLimit(slot); }
            @Override public ItemStack getStackInSlot(int slot) { return delegate.getStackInSlot(slot); }
            @Override public void setStackInSlot(int slot, ItemStack stack) { delegate.setStackInSlot(slot, stack); }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return delegate.extractItem(slot, amount, simulate);
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return allowed(stack) ? delegate.insertItem(slot, stack, simulate) : stack;
            }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return allowed(stack) && delegate.isItemValid(slot, stack);
            }
        };
    }

    private IItemHandler inputInventory() {
        if (variant.feedSlots() == 0) {
            return inbound(catalysts);
        }
        var feed = new RangedWrapper(items, 0, variant.feedSlots());
        return inbound(catalysts == null ? feed : new CombinedInvWrapper(feed, catalysts));
    }

    private IItemHandler combinedInventory() {
        if (catalysts == null) {
            return inbound(items);
        }
        // Preserve unsided output indices for clients and pipes built against older factories.
        return inbound(new IItemHandlerModifiable() {
            private boolean shared(int slot) { return slot == variant.feedSlots(); }
            private boolean old(int slot) { return slot > variant.feedSlots() && slot < variant.inputSlots(); }

            @Override public int getSlots() { return items.getSlots(); }
            @Override public ItemStack getStackInSlot(int slot) {
                return old(slot) ? ItemStack.EMPTY : shared(slot) ? catalysts.getStackInSlot(0) : items.getStackInSlot(slot);
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return old(slot) ? stack : shared(slot) ? catalysts.insertItem(0, stack, simulate)
                        : items.insertItem(slot, stack, simulate);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return old(slot) ? ItemStack.EMPTY : shared(slot) ? catalysts.extractItem(0, amount, simulate)
                        : items.extractItem(slot, amount, simulate);
            }
            @Override public int getSlotLimit(int slot) {
                return old(slot) ? 0 : shared(slot) ? catalysts.getSlotLimit(0) : items.getSlotLimit(slot);
            }
            @Override public boolean isItemValid(int slot, ItemStack stack) {
                return !old(slot) && (shared(slot) ? catalysts.isItemValid(0, stack) : items.isItemValid(slot, stack));
            }
            @Override public void setStackInSlot(int slot, ItemStack stack) {
                if (shared(slot)) {
                    int reserved = reservedCatalysts();
                    if (reserved > 0 && (!catalysts.matches(stack) || stack.getCount() < reserved)) {
                        return;
                    }
                    catalysts.setStackInSlot(0, stack.copyWithCount(Math.min(stack.getCount(), catalysts.getStackLimit(0, stack))));
                } else if (!old(slot)) {
                    items.setStackInSlot(slot, stack);
                }
            }
        });
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
        if (capability == ForgeCapabilities.ENERGY) {
            return power.cast();
        }
        if (capability == ForgeCapabilities.FLUID_HANDLER && fluidStorage != null) {
            int mode = side == null ? FactoryControls.BOTH : controls.side(FactoryControls.relativeSide(side, facing()));
            return switch (mode) {
                case FactoryControls.INPUT -> fluidInput.cast();
                case FactoryControls.OUTPUT -> fluidOutput.cast();
                case FactoryControls.BOTH, FactoryControls.ACCESSIBLE -> fluidBoth.cast();
                default -> LazyOptional.empty();
            };
        }
        if (capability == ForgeCapabilities.ITEM_HANDLER) {
            if (side == null) {
                return full.cast();
            }
            int mode = controls.side(FactoryControls.relativeSide(side, facing()));
            return switch (mode) {
                case FactoryControls.INPUT -> input.cast();
                case FactoryControls.OUTPUT -> output.cast();
                case FactoryControls.BOTH, FactoryControls.ACCESSIBLE -> full.cast();
                default -> LazyOptional.empty();
            };
        }
        return super.getCapability(capability, side);
    }

    private void closeFluidPorts() {
        fluidInput.invalidate();
        fluidOutput.invalidate();
        fluidBoth.invalidate();
    }

    private void openFluidPorts() {
        if (fluidStorage != null) {
            fluidInput = variant.hasFluidInput() ? LazyOptional.of(fluidStorage::inputPort) : LazyOptional.empty();
            fluidOutput = variant.outputTankStart() < variant.tankCount()
                    ? LazyOptional.of(fluidStorage::outputPort) : LazyOptional.empty();
            fluidBoth = LazyOptional.of(fluidStorage::combinedPort);
        }
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        full.invalidate();
        input.invalidate();
        output.invalidate();
        power.invalidate();
        closeFluidPorts();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        openFluidPorts();
        full = LazyOptional.of(this::combinedInventory);
        input = itemInputPort();
        output = itemOutputPort();
        power = LazyOptional.of(() -> battery);
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RedstoneFactoryMenu(id, inventory, variant, this, items, new ContainerData() {
            @Override
            public int get(int index) {
                if (index < 2) {
                    return (energy() >>> (16 * index)) & 0xFFFF;
                }
                if (index < 2 + lines) {
                    var job = work[index - 2];
                    return job == null ? 0 : (int) (1000L * job.paid() / job.cost());
                }
                if (index < 4 + lines) {
                    return (xp >>> (16 * (index - 2 - lines))) & 0xFFFF;
                }
                if (index < 6 + lines) {
                    return (energyCapacity() >>> (16 * (index - 4 - lines))) & 0xFFFF;
                }
                if (index < 8 + lines) {
                    return index == 6 + lines ? catalystCount() : catalystAvailable();
                }
                int relative = index - 8 - lines;
                int value = switch (relative / 2) {
                    case 0 -> controls.pack(accessMode);
                    case 1 -> currentUse();
                    case 2 -> maximumUse();
                    case 3 -> efficiency();
                    default -> 0;
                };
                return (value >>> (16 * (relative % 2))) & 0xFFFF;
            }

            @Override public void set(int index, int value) { }
            @Override public int getCount() { return RedstoneFactoryMenu.dataFields(lines); }
        });
    }

    private record Heat(ItemStack feed, ThermalFactoryPlan recipe, long until) {
        private static final int DURATION = 100;

        boolean applies(long now, ItemStack candidate, ThermalFactoryPlan plan) {
            return until > now && until - now <= DURATION && ItemStack.isSameItemSameTags(feed, candidate) && recipe.matches(plan);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("until", until);
            tag.put("feed", feed.save(new CompoundTag()));
            tag.put("recipe", recipe.save());
            return tag;
        }

        static Heat load(CompoundTag tag, Variant variant) {
            var item = ItemStack.of(tag.getCompound("feed"));
            if (item.isEmpty()) {
                return null;
            }
            var recipe = ThermalFactoryPlan.load(tag.getCompound("recipe"));
            return recipe.valid(variant) ? new Heat(item, recipe, tag.getLong("until")) : null;
        }
    }

    private record Work(List<ItemStack> inputs, ItemStack catalyst, ThermalFactoryPlan plan, List<ItemStack> outputs,
                        int cost, int paid, int sharedItemUse, boolean sharedCatalyst, boolean cycleInput, boolean retainSeed,
                        boolean overflow, ThermalFactoryPlan identity) {
        boolean matchesInputs(List<ItemStack> feed) {
            if (inputs.size() != feed.size()) {
                return false;
            }
            for (int row = 0; row < inputs.size(); row++) {
                if (!ItemStack.isSameItemSameTags(inputs.get(row), feed.get(row))) {
                    return false;
                }
            }
            return true;
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            if (inputs.size() == 1) {
                tag.put("input", inputs.get(0).save(new CompoundTag()));
            } else {
                var feed = new ListTag();
                for (var input : inputs) {
                    feed.add(input.save(new CompoundTag()));
                }
                tag.put("inputs", feed);
            }
            tag.put("plan", plan.save());
            if (!plan.matches(identity)) {
                tag.put("recipe_identity", identity.save());
            }
            if (cost != plan.energy()) {
                tag.putInt("cost", cost);
            }
            tag.putInt("paid", paid);
            if (sharedCatalyst) {
                tag.putBoolean("shared_catalyst", true);
            }
            if (!catalyst.isEmpty()) {
                tag.put("catalyst", catalyst.save(new CompoundTag()));
                tag.putBoolean("consume_catalyst", sharedItemUse > 0);
                if (sharedItemUse > 1) {
                    tag.putInt("shared_item_use", sharedItemUse);
                }
            }
            if (cycleInput) {
                tag.putBoolean("cycle_input", true);
            }
            if (retainSeed) {
                tag.putBoolean("retain_seed", true);
            }
            if (overflow) {
                tag.putBoolean("overflow", true);
            }
            var sampled = new ListTag();
            for (var output : outputs) {
                sampled.add(output.save(new CompoundTag()));
            }
            tag.put("outputs", sampled);
            return tag;
        }

        static Work load(CompoundTag tag, Variant variant) {
            var inputs = new ArrayList<ItemStack>();
            if (tag.contains("inputs", Tag.TAG_LIST)) {
                var feed = tag.getList("inputs", Tag.TAG_COMPOUND);
                for (int row = 0; row < feed.size(); row++) {
                    inputs.add(ItemStack.of(feed.getCompound(row)));
                }
            } else {
                inputs.add(ItemStack.of(tag.getCompound("input")));
            }
            int outputSlots = variant.outputsPerLine();
            var plan = ThermalFactoryPlan.load(tag.getCompound("plan"));
            int cost = tag.contains("cost", Tag.TAG_INT) ? tag.getInt("cost") : plan.energy();
            int paid = tag.getInt("paid");
            if (inputs.size() != variant.feedRows() || !inputs.isEmpty() && inputs.stream().allMatch(ItemStack::isEmpty)
                    || !plan.valid(variant) || cost < 1 || cost > plan.energy() || paid < 0 || paid > cost) {
                return null;
            }
            var sampled = tag.getList("outputs", Tag.TAG_COMPOUND);
            var outputs = new ArrayList<ItemStack>();
            for (int index = 0; index < sampled.size(); index++) {
                var stack = ItemStack.of(sampled.getCompound(index));
                if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) {
                    return null;
                }
                outputs.add(stack);
            }
            if (!tag.contains("outputs") && plan.fluid() == null && outputSlots == 1 && plan.products().get(0).chance() == 1) {
                // Redstone factory saves from before sampled outputs were stored carry a single guaranteed result.
                outputs.add(plan.products().get(0).stack().copy());
            }
            if (outputs.size() > outputSlots || !tag.contains("outputs") && outputs.isEmpty()) {
                return null;
            }
            var catalyst = ItemStack.of(tag.getCompound("catalyst"));
            var identity = tag.contains("recipe_identity", Tag.TAG_COMPOUND)
                    ? ThermalFactoryPlan.load(tag.getCompound("recipe_identity")) : plan;
            if (variant.hasFluidTanks() && !identity.valid(variant)) {
                return null;
            }
            int sharedItemUse = tag.contains("shared_item_use", Tag.TAG_INT) ? tag.getInt("shared_item_use")
                    : tag.getBoolean("consume_catalyst") ? 1 : 0;
            if (sharedItemUse < 0 || sharedItemUse > 64 || sharedItemUse > 0 && catalyst.isEmpty()) {
                return null;
            }
            return new Work(List.copyOf(inputs), catalyst, plan, List.copyOf(outputs), cost, paid,
                    sharedItemUse, tag.getBoolean("shared_catalyst"), tag.getBoolean("cycle_input"),
                    variant.process() == RedstoneFactoryBlock.Process.INSOLATING && tag.getBoolean("retain_seed"),
                    tag.getBoolean("overflow"), identity);
        }
    }
}
