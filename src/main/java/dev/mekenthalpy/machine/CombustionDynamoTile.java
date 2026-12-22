package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.DynamoFuelRecipe;
import dev.mekenthalpy.recipe.ElementalRecipe;
import dev.mekenthalpy.recipe.ElementalRecipe.Kind;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import dev.mekenthalpy.recipe.DynamoFallbackFuel;
import org.jetbrains.annotations.Nullable;
import dev.mekenthalpy.recipe.FluidDynamoFuelRecipe;
import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.chemical.BasicChemicalTank;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.common.capabilities.holder.chemical.ChemicalTankHelper;
import mekanism.common.capabilities.holder.chemical.IChemicalTankHolder;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.component.config.slot.ChemicalSlotInfo;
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

public final class CombustionDynamoTile extends ThermalCoupledTile implements MachineUpgrades.GeneratorHost {
    public static final long CAPACITY = 32_000;
    private static final int MAX_PAID_BURN_TICKS = DynamoFuelRecipe.MAX_BURN_TICKS * MachineUpgrades.MAX_FUEL_DURATION_MULTIPLIER * 4;
    private static final int MAX_PAID_RATE = DynamoFuelRecipe.MAX_ENERGY_PER_TICK * MachineUpgrades.MAX_GENERATION_MULTIPLIER * 5;
    private static final String BURN = "mekenthalpy_combustion_burn";
    private final MachineRecipeIndex<SingleRecipeInput, DynamoFuelRecipe> recipes =
            new MachineRecipeIndex<>(DynamoFuelRecipe.TYPE, DynamoFuelRecipe.CODEC.codec());
    private final MachineRecipeIndex<FluidDynamoFuelRecipe.Input, FluidDynamoFuelRecipe> fluidRecipes =
            new MachineRecipeIndex<>(FluidDynamoFuelRecipe.TYPE, FluidDynamoFuelRecipe.CODEC.codec());

    private AugmentableMachineEnergy<CombustionDynamoTile> energy;
    private InputInventorySlot fuel;
    private IExtendedFluidTank fuelTank;
    private IExtendedFluidTank coolant;
    private final ElementalRecipes elements = new ElementalRecipes();
    private EnergyInventorySlot battery;
    private OutputInventorySlot containerReturn;
    private int burnRemaining;
    private int burnDuration;
    private int burnRate;
    private int burnTail;
    private int burnPaidInTick;
    private int heatShare;
    private int heatRemainder;
    private long paidThisStep;
    // Electric energy actually stored this tick. Boiler heat and rejected work are excluded.
    private long generatedLastTick;
    public long generatedLastTick() { return generatedLastTick; }
    private IChemicalTank steam;
    private IExtendedFluidTank water;
    private boolean boilerBurn;
    private int steamMode;
    public static final int FUEL_POWER = 0;
    public static final int WATER_POWER = 1;
    public static final int BOILER = 2;
    public static final int TURBINE = 3;
    private static final int HEAT_PER_STEAM = 40;
    private static final int POWER_PER_STEAM = 32;

    public CombustionDynamoTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        if (steam != null) {
            var wet = configComponent.getConfig(TransmissionType.FLUID);
            wet.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, water));
            wet.setCanEject(false);
            var gas = configComponent.getConfig(TransmissionType.CHEMICAL);
            gas.addSlotInfo(DataType.INPUT, new ChemicalSlotInfo(true, false, steam));
            gas.addSlotInfo(DataType.OUTPUT, new ChemicalSlotInfo(false, true, steam));
            for (var side : RelativeSide.values()) {
                if (side != RelativeSide.BACK) wet.setDataType(DataType.INPUT, side);
                gas.setDataType(side == RelativeSide.BACK ? DataType.OUTPUT : DataType.INPUT, side);
            }
            gas.setEjecting(true);
        }
        if (usesFluid()) {
            var fluids = configComponent.getConfig(TransmissionType.FLUID);
            if (coolant == null) {
                fluids.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, fuelTank));
            } else {
                fluids.addSlotInfo(DataType.INPUT, new FluidSlotInfo(true, false, fuelTank, coolant));
                fluids.addSlotInfo(DataType.INPUT_1, new FluidSlotInfo(true, false, fuelTank));
                fluids.addSlotInfo(DataType.INPUT_2, new FluidSlotInfo(true, false, coolant));
            }
            fluids.setCanEject(false);
            for (var side : RelativeSide.values()) {
                if (side != RelativeSide.BACK) {
                    // The five legacy fuel faces stay functional. The top is the shared
                    // fill port, and INPUT_2 may be assigned to a dedicated coolant line.
                    fluids.setDataType(coolant == null || side == RelativeSide.TOP ? DataType.INPUT : DataType.INPUT_1, side);
                }
            }
        }
        if (fuel == null) {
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
                () -> MachineUpgrades.stats(this).generatorExportRate(isReactant()
                        ? Math.max(burnRate, DynamoFuelRecipe.MAX_ENERGY_PER_TICK) : DynamoFuelRecipe.MAX_ENERGY_PER_TICK), true)
                .setOutputData(configComponent, TransmissionType.ENERGY);
        if (steam != null) {
            ejectorComponent.setOutputData(configComponent, TransmissionType.CHEMICAL);
            // Steam is the only chemical tank. Retain turbine feed while the coil keeps exporting power.
            ejectorComponent.setCanEject(type -> type != TransmissionType.CHEMICAL || !turbineMode());
        }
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
        boolean steamLayout = variant().supportsSteam();
        int fuelX = steamLayout ? SingleMachineLayout.STEAM_FUEL_X : SingleMachineLayout.INPUT_X;
        if (!usesFluid() || isReactant()) {
            fuel = InputInventorySlot.at(this::acceptsFuel, listener, fuelX,
                    variant() == CombustionDynamoBlocks.Variant.FOOD ? SingleMachineLayout.PAIR_TOP_Y : SingleMachineLayout.MIDDLE_Y);
            holder.addSlot(fuel);
        }
        battery = EnergyInventorySlot.drain(energy, listener, steamLayout ? SingleMachineLayout.CENTER_X : SingleMachineLayout.OUTPUT_X,
                steamLayout ? SingleMachineLayout.STEAM_CHARGE_Y : SingleMachineLayout.MIDDLE_Y);
        holder.addSlot(battery);
        if (variant() == CombustionDynamoBlocks.Variant.FOOD) {
            containerReturn = OutputInventorySlot.at(listener, fuelX, SingleMachineLayout.PAIR_BOTTOM_Y);
            holder.addSlot(containerReturn);
        }
        return holder.build();
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        if (variant().supportsSteam()) {
            var holder = FluidTankHelper.forSideWithConfig(this);
            water = holder.addTank(AugmentableFluidTank.input(this, 16000,
                  stack -> !(getLevel() instanceof ServerLevel) || steamService() == WATER_POWER || steamService() == BOILER,
                  stack -> stack.is(net.minecraft.tags.FluidTags.WATER), listener));
            return holder.build();
        }
        if (!usesFluid()) {
            return super.getInitialFluidTanks(listener);
        }
        var holder = FluidTankHelper.forSideWithConfig(this);
        fuelTank = holder.addTank(AugmentableFluidTank.input(this, FluidDynamoFuelRecipe.TANK_CAPACITY, this::acceptsFluidFuel, listener));
        if (!isReactant()) {
            coolant = holder.addTank(AugmentableFluidTank.input(this, ElementalRecipe.CAPACITY,
                    stack -> !(getLevel() instanceof ServerLevel) || MachineUpgrades.hasElementalMode(this, MachineUpgrades.stats(this), coolingKind()),
                    stack -> !(getLevel() instanceof ServerLevel level) || elements.accepts(level, coolingKind(), stack), listener));
        }
        return holder.build();
    }

    @Override
    public IChemicalTankHolder getInitialChemicalTanks(IContentsListener listener) {
        if (!variant().supportsSteam()) return super.getInitialChemicalTanks(listener);
        var holder = ChemicalTankHelper.forSideWithConfig(this);
        steam = BasicChemicalTank.createModern(32000,
              (chemical, access) -> access != AutomationType.EXTERNAL || !turbineMode(),
              (chemical, access) -> access == AutomationType.INTERNAL || turbineMode(),
              stack -> stack.is(MekanismChemicals.STEAM), listener);
        holder.addTank(steam);
        return holder.build();
    }

    public IChemicalTank steam() { return steam; }
    public IExtendedFluidTank water() { return water; }

    public int steamService() {
        if (!(getLevel() instanceof ServerLevel)) return steamMode;
        if (burnRemaining > 0) return boilerBurn ? BOILER : variant() == CombustionDynamoBlocks.Variant.STEAM ? WATER_POWER : FUEL_POWER;
        var stats = MachineUpgrades.stats(this);
        if (MachineUpgrades.boiler(this, stats)) return BOILER;
        if (MachineUpgrades.turbine(this, stats)) return TURBINE;
        return variant() == CombustionDynamoBlocks.Variant.STEAM ? WATER_POWER : FUEL_POWER;
    }

    private boolean turbineMode() { return steam != null && steamService() == TURBINE; }

    public IExtendedFluidTank coolant() {
        return coolant;
    }

    private Kind coolingKind() {
        return variant() == CombustionDynamoBlocks.Variant.LAVA ? Kind.ISENTROPIC : Kind.CLOSED_LOOP;
    }

    public boolean isReactant() {
        return variant() == CombustionDynamoBlocks.Variant.REACTANT;
    }

    public CombustionDynamoBlocks.Variant variant() {
        return ((CombustionDynamoBlocks.DynamoBlock) getBlockHolder().value()).variant();
    }

    public boolean usesFluid() {
        return variant().fluidKind() != null || isReactant();
    }

    @Override
    protected boolean onUpdateServer() {
        boolean sendUpdate = super.onUpdateServer();
        generatedLastTick = 0;
        battery.drainContainer();
        boolean producing = canFunction() && generate((ServerLevel) getLevel());
        if (producing) tryCooling(paidThisStep, () -> generate((ServerLevel) getLevel()));
        if (buffer != null) simulate();
        setActive(producing);
        return sendUpdate;
    }

    private boolean generate(ServerLevel level) {
        var stats = MachineUpgrades.stats(this);
        int mode = steam == null ? FUEL_POWER : steamService();
        long room = energy.getNeeded();
        if (mode == TURBINE) {
            // A turbine has no second fuel calculation, recovery bonus or free condensate.
            int amount = (int) Math.min(Math.min(steam.getStored(), 4L), room / POWER_PER_STEAM);
            if (amount == 0) return false;
            long generated = (long) amount * POWER_PER_STEAM;
            if (energy.insert(generated, Action.SIMULATE, AutomationType.INTERNAL) != 0) return false;
            steam.extract(amount, Action.EXECUTE, AutomationType.INTERNAL);
            generatedLastTick += generated - energy.insert(generated, Action.EXECUTE, AutomationType.INTERNAL);
            paidThisStep = generated;
            return true;
        }
        if (mode == BOILER) {
            if (steam.getNeeded() == 0 || water.isEmpty()) return false;
            if (burnRemaining == 0 && !ignite(level, Long.MAX_VALUE, stats)) return false;
            long remaining = (long) (burnRemaining - 1) * burnRate + burnTail - burnPaidInTick;
            int amount = (int) Math.min(Math.min(burnRate, remaining), Math.min(steam.getNeeded(), water.getFluidAmount()));
            if (amount <= 0) return false;
            var product = new ChemicalStack(MekanismChemicals.STEAM, amount);
            if (!steam.insert(product, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) return false;
            water.extract(amount, Action.EXECUTE, AutomationType.INTERNAL);
            steam.insert(product, Action.EXECUTE, AutomationType.INTERNAL);
            paidThisStep = (long) amount * HEAT_PER_STEAM;
            payBurn(amount);
            return true;
        }
        if (room == 0 || mode == WATER_POWER && water.isEmpty()) return false;
        if (burnRemaining == 0 && !ignite(level, room, stats)) {
            return false;
        }
        long fuelEnergy = (long) (burnRemaining - 1) * burnRate + burnTail - burnPaidInTick;
        long offered = Math.min(fuelEnergy, stats.generatorProductionLimit(burnRate, room, energy.getMaxEnergy()));
        // Split only the accepted gross payment. The fractional heat belongs to this burn.
        long split = offered * heatShare + heatRemainder;
        long thermal = split / ElementalRecipe.SCALE;
        long electric = offered - thermal;
        if (offered <= 0 || electric > room) return false;
        if (electric > 0 && energy.insert(electric, Action.EXECUTE, AutomationType.INTERNAL) != 0) {
            throw new IllegalStateException("Internal dynamo container rejected a reserved payment");
        }
        generatedLastTick += electric;
        if (thermal > 0) buffer.handleHeat(thermal);
        heatRemainder = (int) (split % ElementalRecipe.SCALE);
        if (mode == WATER_POWER) water.extract(1, Action.EXECUTE, AutomationType.INTERNAL);
        paidThisStep = offered;
        payBurn((int) offered);
        return true;
    }

    private void payBurn(int amount) {
        burnPaidInTick += amount;
        burnRemaining -= burnPaidInTick / burnRate;
        burnPaidInTick %= burnRate;
        if (burnRemaining == 1 && burnPaidInTick == burnTail) {
            burnRemaining = 0;
            burnPaidInTick = 0;
        }
        markForSave();
    }

    private boolean ignite(ServerLevel level, long room, MachineUpgrades.Stats stats) {
        boolean throttled = stats.throttleMinimumRate().isPresent();
        if (isReactant()) {
            var reaction = elements.find(level, Kind.REACTION, fuelTank.getFluid(), fuel.getStack());
            boolean specialized = MachineUpgrades.hasElementalMode(this, stats, Kind.REACTION);
            if (reaction == null || specialized && !reaction.elemental()) return false;
            var plan = BurnPlan.calculate(reaction.ticks(), reaction.rate(), stats, specialized ? reaction : null);
            int split = MachineUpgrades.cogenerating(this, stats) ? reaction.heatShare() : 0;
            if (!throttled && room < plan.firstPayment() - plan.firstPayment() * split / ElementalRecipe.SCALE) return false;
            // Both inputs were checked against one recipe. Pay once, before the first tick.
            fuel.shrinkStack(reaction.reactant().orElseThrow().count(), Action.EXECUTE);
            fuelTank.extract(reaction.fluid().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            startBurn(plan);
            heatShare = split;
            return true;
        }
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
            ElementalRecipe treatment = null;
            if (MachineUpgrades.hasElementalMode(this, stats, coolingKind())) {
                treatment = elements.find(level, coolingKind(), coolant.getFluid(), ItemStack.EMPTY);
                if (treatment == null) return false;
            }
            var plan = BurnPlan.calculate(recipe.burnTicks(), recipe.energyPerTick(), stats, treatment);
            if (!throttled && room < plan.firstPayment()) {
                return false;
            }
            fuelTank.extract(recipe.input().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            if (treatment != null && treatment.kind() == Kind.ISENTROPIC) {
                coolant.extract(treatment.fluid().amount(), Action.EXECUTE, AutomationType.INTERNAL);
            }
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
        boolean boil = steam != null && MachineUpgrades.boiler(this, stats);
        int rate = recipe.energyPerTick();
        if (!boil && variant() == CombustionDynamoBlocks.Variant.STEAM) rate = Math.min(DynamoFuelRecipe.MAX_ENERGY_PER_TICK, rate * 6 / 5);
        var plan = BurnPlan.calculate(recipe.burnTicksFor(input), rate, stats, null);
        if (boil) {
            long total = ((long) (plan.ticks() - 1) * plan.rate() + plan.tail()) / HEAT_PER_STEAM;
            if (total == 0) return false;
            int flow = Math.ceilDiv(plan.rate(), HEAT_PER_STEAM);
            int duration = (int) Math.ceilDiv(total, flow);
            plan = new BurnPlan(duration, flow, (int) (total - (long) (duration - 1) * flow));
        }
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
        boilerBurn = boil;
        return true;
    }

    private void startBurn(BurnPlan plan) {
        heatRemainder = 0;
        heatShare = 0;
        burnDuration = plan.ticks();
        burnRemaining = burnDuration;
        burnRate = plan.rate();
        burnTail = plan.tail();
        burnPaidInTick = 0;
    }

    private record BurnPlan(int ticks, int rate, int tail) {
        static BurnPlan calculate(int nativeTicks, int nativeRate, MachineUpgrades.Stats stats, @Nullable ElementalRecipe treatment) {
            int rate = stats.generatorPower(nativeRate);
            long energy = stats.generatorFuelEnergy((long) stats.generatorBurnTicks(nativeTicks) * nativeRate);
            if (treatment != null) {
                rate = rate * treatment.power() / ElementalRecipe.SCALE;
                energy = energy * treatment.energy() / ElementalRecipe.SCALE;
            }
            int ticks = (int) Math.ceilDiv(energy, rate);
            int tail = (int) (energy - (long) (ticks - 1) * rate);
            return new BurnPlan(ticks, rate, tail);
        }

        int firstPayment() {
            return ticks == 1 ? tail : rate;
        }
    }

    private boolean acceptsFuel(ItemStack stack) {
        return !(getLevel() instanceof ServerLevel level) || (isReactant()
                ? elements.accepts(level, stack) : findItemFuel(level, stack, false) != null);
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
        if (!(getLevel() instanceof ServerLevel level)) return true;
        if (isReactant()) return elements.accepts(level, Kind.REACTION, stack);
        return fluidRecipes.entries(level).stream()
                .map(entry -> entry.holder().value())
                .anyMatch(candidate -> candidate.generator() == variant().fluidKind() && candidate.input().ingredient().test(stack));
    }

    public AugmentableMachineEnergy<CombustionDynamoTile> energy() {
        return energy;
    }

    public IExtendedFluidTank fuelTank() {
        return fuelTank;
    }

    public int heatShare() { return burnRemaining == 0 ? 0 : heatShare; }

    public int burnRemaining() {
        return burnRemaining;
    }

    public double flameLevel() {
        return burnDuration == 0 ? 0 : (double) burnRemaining / burnDuration;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(mekanism.common.inventory.container.sync.SyncableLong.create(this::generatedLastTick, value -> generatedLastTick = value));
        menu.track(SyncableInt.create(() -> burnRemaining, value -> burnRemaining = value));
        menu.track(SyncableInt.create(() -> burnDuration, value -> burnDuration = value));
        if (steam != null) menu.track(SyncableInt.create(this::steamService, value -> steamMode = value));
        if (isReactant()) menu.track(SyncableInt.create(this::heatShare, value -> heatShare = value));
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (burnRemaining > 0) {
            var burn = new CompoundTag();
            burn.putInt("remaining", burnRemaining);
            burn.putInt("duration", burnDuration);
            burn.putInt("rate", burnRate);
            if (boilerBurn) burn.putBoolean("boiler", true);
            if (heatShare != 0) {
                burn.putInt("heat_share", heatShare);
                burn.putInt("heat_remainder", heatRemainder);
            }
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
        boilerBurn = steam != null && burn.getBoolean("boiler");
        heatShare = isReactant() ? Math.clamp(burn.getInt("heat_share"), 0, 7500) : 0;
        heatRemainder = heatShare == 0 ? 0 : Math.clamp(burn.getInt("heat_remainder"), 0, ElementalRecipe.SCALE - 1);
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
