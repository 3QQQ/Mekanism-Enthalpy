package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.DynamoFuelRecipe;
import dev.mekenthalpy.recipe.DynamoFallbackFuel;
import org.jetbrains.annotations.Nullable;
import dev.mekenthalpy.recipe.FluidDynamoFuelRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.upgrade.MachineUpgrades;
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
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;

public final class CombustionDynamoTile extends EnthalpyConfigurableTile implements MachineUpgrades.GeneratorHost {
    public static final long CAPACITY = 32_000;
    private static final int MAX_PAID_BURN_TICKS = DynamoFuelRecipe.MAX_BURN_TICKS * MachineUpgrades.MAX_FUEL_DURATION_MULTIPLIER;
    private static final int MAX_PAID_RATE = DynamoFuelRecipe.MAX_ENERGY_PER_TICK * MachineUpgrades.MAX_GENERATION_MULTIPLIER;
    private static final String BURN = "mekenthalpy_combustion_burn";
    private final MachineRecipeIndex<SingleRecipeInput, DynamoFuelRecipe> recipes =
            new MachineRecipeIndex<>(DynamoFuelRecipe.TYPE, DynamoFuelRecipe.CODEC.codec());
    private final MachineRecipeIndex<FluidDynamoFuelRecipe.Input, FluidDynamoFuelRecipe> fluidRecipes =
            new MachineRecipeIndex<>(FluidDynamoFuelRecipe.TYPE, FluidDynamoFuelRecipe.CODEC.codec());

    private AugmentableMachineEnergy<CombustionDynamoTile> energy;
    private InputInventorySlot fuel;
    private IExtendedFluidTank fuelTank;
    private EnergyInventorySlot battery;
    private OutputInventorySlot containerReturn;
    private int burnRemaining;
    private int burnDuration;
    private int burnRate;
    private int burnTail;
    private int burnPaidInTick;

    public CombustionDynamoTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        if (usesFluid()) {
            var fluids = configComponent.setupInputConfig(TransmissionType.FLUID, fuelTank);
            for (var side : RelativeSide.values()) {
                if (side != RelativeSide.BACK) {
                    fluids.setDataType(DataType.INPUT, side);
                }
            }
            items.setDataType(DataType.ENERGY, RelativeSide.RIGHT);
        } else {
            items.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, fuel));
            items.addSlotInfo(DataType.INPUT_2, new InventorySlotInfo(true, true, fuel, battery));
            for (var side : RelativeSide.values()) {
                if (side != RelativeSide.BACK) {
                    items.setDataType(DataType.INPUT, side);
                }
            }
            items.setDataType(DataType.INPUT_2, RelativeSide.RIGHT);
        }
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, battery));
        items.setCanEject(containerReturn != null);
        if (containerReturn != null) {
            items.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, containerReturn));
            items.addSlotInfo(DataType.INPUT_OUTPUT, new InventorySlotInfo(true, true, containerReturn, fuel));
            items.setDataType(DataType.INPUT_OUTPUT, RelativeSide.FRONT);
        }

        var power = configComponent.setupOutputConfig(TransmissionType.ENERGY, energy);
        power.setDataType(DataType.OUTPUT, RelativeSide.BACK);
        power.setEjecting(true);
        ejectorComponent = new TileComponentEjector(this,
                () -> MachineUpgrades.stats(this).generatorExportRate(DynamoFuelRecipe.MAX_ENERGY_PER_TICK), true)
                .setOutputData(configComponent, TransmissionType.ENERGY);
        if (containerReturn != null) {
            ejectorComponent.setOutputData(configComponent, TransmissionType.ITEM);
        }
    }

    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        var holder = EnergyContainerHelper.forSideWithConfig(this);
        energy = AugmentableMachineEnergy.output(this, listener);
        holder.addContainer(energy);
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        if (!usesFluid()) {
            fuel = InputInventorySlot.at(this::acceptsFuel, listener, SingleMachineLayout.INPUT_X,
                    variant() == CombustionDynamoBlocks.Variant.FOOD ? SingleMachineLayout.PAIR_TOP_Y : SingleMachineLayout.MIDDLE_Y);
            holder.addSlot(fuel);
        }
        battery = EnergyInventorySlot.drain(energy, listener, SingleMachineLayout.OUTPUT_X, SingleMachineLayout.MIDDLE_Y);
        holder.addSlot(battery);
        if (variant() == CombustionDynamoBlocks.Variant.FOOD) {
            containerReturn = OutputInventorySlot.at(listener, SingleMachineLayout.INPUT_X, SingleMachineLayout.PAIR_BOTTOM_Y);
            holder.addSlot(containerReturn);
        }
        return holder.build();
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        if (!usesFluid()) {
            return super.getInitialFluidTanks(listener);
        }
        var holder = FluidTankHelper.forSideWithConfig(this);
        fuelTank = holder.addTank(AugmentableFluidTank.input(this, FluidDynamoFuelRecipe.TANK_CAPACITY, this::acceptsFluidFuel, listener));
        return holder.build();
    }

    public CombustionDynamoBlocks.Variant variant() {
        return ((CombustionDynamoBlocks.DynamoBlock) getBlockHolder().value()).variant();
    }

    public boolean usesFluid() {
        return variant().fluidKind() != null;
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        battery.drainContainer();
        boolean producing = canFunction() && generate((ServerLevel) getLevel());
        setActive(producing);
        return sendUpdate;
    }

    private boolean generate(ServerLevel level) {
        long room = energy.getNeeded();
        if (room == 0) {
            return false;
        }
        var stats = MachineUpgrades.stats(this);
        if (burnRemaining == 0 && !ignite(level, room, stats)) {
            return false;
        }
        long fuelEnergy = (long) (burnRemaining - 1) * burnRate + burnTail - burnPaidInTick;
        long offered = Math.min(fuelEnergy, stats.generatorProductionLimit(burnRate, room, energy.getMaxEnergy()));
        if (offered > room) {
            return false;
        }
        long generated = offered - energy.insert(offered, Action.EXECUTE, AutomationType.INTERNAL);
        if (generated == 0) {
            return false;
        }
        burnPaidInTick += (int) generated;
        burnRemaining -= burnPaidInTick / burnRate;
        burnPaidInTick %= burnRate;
        if (burnRemaining == 1 && burnPaidInTick == burnTail) {
            burnRemaining = 0;
            burnPaidInTick = 0;
        }
        markForSave();
        return true;
    }

    private boolean ignite(ServerLevel level, long room, MachineUpgrades.Stats stats) {
        boolean throttled = stats.throttleMinimumRate().isPresent();
        if (usesFluid()) {
            var stack = fuelTank.getFluid();
            if (stack.isEmpty()) {
                return false;
            }
            var recipe = fluidRecipes.entries(level).stream().map(entry -> entry.holder().value())
                    .filter(candidate -> candidate.generator() == variant().fluidKind() && candidate.input().test(stack))
                    .findFirst().orElse(null);
            if (recipe == null) {
                return false;
            }
            var plan = BurnPlan.calculate(recipe.burnTicks(), recipe.energyPerTick(), stats);
            if (!throttled && room < plan.firstPayment()) {
                return false;
            }
            fuelTank.extract(recipe.input().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            startBurn(plan);
            return true;
        }
        if (fuel.isEmpty()) {
            return false;
        }
        var input = fuel.getStack();
        var recipe = findItemFuel(level, input, true);
        if (recipe == null) {
            return false;
        }
        var plan = BurnPlan.calculate(recipe.burnTicksFor(input), recipe.energyPerTick(), stats);
        if (!throttled && room < plan.firstPayment()) {
            return false;
        }
        var remainder = recipe.remainder().orElse(ItemStack.EMPTY);
        if (!remainder.isEmpty() && !containerReturn.insertItem(remainder, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return false;
        }
        fuel.shrinkStack(recipe.input().count(), Action.EXECUTE);
        if (!remainder.isEmpty()) {
            containerReturn.insertItem(remainder, Action.EXECUTE, AutomationType.INTERNAL);
        }
        startBurn(plan);
        return true;
    }

    private void startBurn(BurnPlan plan) {
        burnDuration = plan.ticks();
        burnRemaining = burnDuration;
        burnRate = plan.rate();
        burnTail = plan.tail();
        burnPaidInTick = 0;
    }

    private record BurnPlan(int ticks, int rate, int tail) {
        static BurnPlan calculate(int nativeTicks, int nativeRate, MachineUpgrades.Stats stats) {
            int rate = stats.generatorPower(nativeRate);
            long energy = stats.generatorFuelEnergy((long) stats.generatorBurnTicks(nativeTicks) * nativeRate);
            int ticks = (int) Math.ceilDiv(energy, rate);
            int tail = (int) (energy - (long) (ticks - 1) * rate);
            return new BurnPlan(ticks, rate, tail);
        }

        int firstPayment() {
            return ticks == 1 ? tail : rate;
        }
    }

    private boolean acceptsFuel(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || findItemFuel(level, stack, false) != null;
    }

    private @Nullable DynamoFuelRecipe findItemFuel(ServerLevel level, ItemStack stack, boolean requireCount) {
        var kind = variant().itemKind();
        boolean defined = false;
        for (var entry : recipes.entries(level)) {
            var recipe = entry.holder().value();
            if (recipe.generator() != kind || !recipe.input().ingredient().test(stack)) {
                continue;
            }
            defined = true;
            if ((!requireCount || recipe.input().test(stack)) && recipe.burnTicksFor(stack) > 0) {
                return recipe;
            }
        }
        return defined ? null : DynamoFallbackFuel.resolve(kind, stack);
    }

    private boolean acceptsFluidFuel(FluidStack stack) {
        return !(getLevel() instanceof ServerLevel level) || fluidRecipes.entries(level).stream()
                .map(entry -> entry.holder().value())
                .anyMatch(candidate -> candidate.generator() == variant().fluidKind() && candidate.input().ingredient().test(stack));
    }

    public AugmentableMachineEnergy<CombustionDynamoTile> energy() {
        return energy;
    }

    public IExtendedFluidTank fuelTank() {
        return fuelTank;
    }

    public int burnRemaining() {
        return burnRemaining;
    }

    public double flameLevel() {
        return burnDuration == 0 ? 0 : (double) burnRemaining / burnDuration;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableInt.create(() -> burnRemaining, value -> burnRemaining = value));
        menu.track(SyncableInt.create(() -> burnDuration, value -> burnDuration = value));
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (burnRemaining > 0) {
            var burn = new CompoundTag();
            burn.putInt("remaining", burnRemaining);
            burn.putInt("duration", burnDuration);
            burn.putInt("rate", burnRate);
            if (burnTail != burnRate) {
                burn.putInt("last_rate", burnTail);
            }
            if (burnPaidInTick > 0) {
                burn.putInt("paid_in_tick", burnPaidInTick);
            }
            tag.put(BURN, burn);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        var burn = tag.getCompound(BURN);
        int duration = burn.getInt("duration");
        int remaining = burn.getInt("remaining");
        int rate = burn.getInt("rate");
        int tail = burn.contains("last_rate") ? burn.getInt("last_rate") : rate;
        int paid = burn.getInt("paid_in_tick");
        if (remaining > 0 && remaining <= duration && duration <= MAX_PAID_BURN_TICKS
                && rate > 0 && rate <= MAX_PAID_RATE && tail > 0 && tail <= rate
                && paid >= 0 && paid < (remaining == 1 ? tail : rate)) {
            burnRemaining = remaining;
            burnDuration = duration;
            burnRate = rate;
            burnTail = tail;
            burnPaidInTick = paid;
        } else {
            burnRemaining = 0;
            burnDuration = 0;
            burnRate = 0;
            burnTail = 0;
            burnPaidInTick = 0;
        }
    }
}
