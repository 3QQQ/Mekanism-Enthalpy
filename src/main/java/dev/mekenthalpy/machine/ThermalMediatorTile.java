package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.recipe.ElementalRecipe;
import dev.mekenthalpy.recipe.ElementalRecipe.Kind;
import java.util.function.BooleanSupplier;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class ThermalMediatorTile extends ThermalCoupledTile {
    private final ElementalRecipes recipes = new ElementalRecipes();
    private IExtendedFluidTank coolant;
    private long lastWork = Long.MIN_VALUE;
    private int chance, dose, neighbours, lastDose;
    private boolean lastAssisted;

    public ThermalMediatorTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var config = configComponent.setupInputConfig(TransmissionType.FLUID, coolant);
        for (var side : RelativeSide.values()) config.setDataType(DataType.INPUT, side);
        ejectorComponent = new TileComponentEjector(this);
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        var holder = FluidTankHelper.forSideWithConfig(this);
        coolant = holder.addTank(AugmentableFluidTank.input(this, ElementalRecipe.CAPACITY,
                fluid -> !(getLevel() instanceof ServerLevel level) || recipes.accepts(level, Kind.MEDIATION, fluid), listener));
        return holder.build();
    }

    public IExtendedFluidTank coolant() { return coolant; }
    public int chance() { return chance; }
    public int dose() { return dose; }
    public int lastDose() { return lastDose; }
    public boolean assisted() { return lastAssisted; }
    public int neighbours() { return neighbours; }

    private @Nullable ElementalRecipe ready() {
        if (isRemoved() || !(getLevel() instanceof ServerLevel level) || !canFunction()) return null;
        return recipes.find(level, Kind.MEDIATION, coolant.getFluid(), ItemStack.EMPTY);
    }

    @Override
    protected boolean onUpdateServer() {
        boolean update = super.onUpdateServer();
        var level = (ServerLevel) getLevel();
        simulate();
        var recipe = ready();
        if (lastWork == Long.MIN_VALUE || level.getGameTime() - lastWork >= 20) {
            lastDose = 0;
            lastAssisted = false;
        }
        chance = recipe == null ? 0 : recipe.chance();
        dose = recipe == null ? 0 : recipe.fluid().amount();
        neighbours = 0;
        if (recipe != null) {
            for (var side : Direction.values()) {
                var pos = worldPosition.relative(side);
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof EnthalpyConfigurableTile machine
                        && (machine instanceof CombustionDynamoTile || machine instanceof InductionReclaimerTile
                        || machine instanceof ColdFormerTile || machine instanceof FractionatorTile
                        || machine instanceof OrganicInfuserTile || machine instanceof FluidTransposerTile
                        || machine instanceof WetSieveTile || machine instanceof RockMelterTile || machine instanceof SolidProcessorTile)) {
                    neighbours++;
                    machine.offerCooling(this);
                }
            }
        }
        setActive(lastWork != Long.MIN_VALUE && level.getGameTime() - lastWork < 10);
        return update;
    }

    // Distribute the extra work across time instead of drawing again on chunk reload.
    // A blocked target must neither spend coolant nor accumulate idle-time credit.
    boolean accelerate(long load, BooleanSupplier work) {
        var recipe = ready();
        if (recipe == null) return false;
        long now = getLevel().getGameTime();
        long units = Math.max(1L, Math.ceilDiv(load, recipe.joulesPerDose()));
        if (units > coolant.getFluidAmount() / recipe.fluid().amount()) return false;
        int amount = (int) units * recipe.fluid().amount();
        long heat = units * recipe.heatCost();
        // Absorption cooling uses only heat supplied above the local ambient floor.
        // Spend heat only on bonus slots that would not run on coolant alone.
        int phase = Math.floorMod(now * 3700L + Math.floorDiv(now, 100), ElementalRecipe.SCALE);
        boolean assisted = phase >= recipe.chance();
        if (assisted && (heat == 0 || phase >= recipe.assistedChance()
                || buffer.getHeat() - heat < buffer.getHeatCapacity() * ambientTemperature.getAsDouble())) return false;
        if (coolant.extract(amount, Action.SIMULATE, AutomationType.INTERNAL).getAmount() != amount || !work.getAsBoolean()) return false;
        coolant.extract(amount, Action.EXECUTE, AutomationType.INTERNAL);
        if (assisted) buffer.setHeat(buffer.getHeat() - heat);
        lastAssisted = assisted;
        lastDose = amount;
        lastWork = now;
        return true;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableInt.create(this::chance, value -> chance = value));
        menu.track(SyncableInt.create(this::dose, value -> dose = value));
        menu.track(SyncableInt.create(this::neighbours, value -> neighbours = value));
        menu.track(SyncableInt.create(this::lastDose, value -> lastDose = value));
        menu.track(mekanism.common.inventory.container.sync.SyncableBoolean.create(this::assisted, value -> lastAssisted = value));
    }
}
