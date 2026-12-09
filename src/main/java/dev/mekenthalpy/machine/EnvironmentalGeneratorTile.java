package dev.mekenthalpy.machine;

import dev.mekenthalpy.recipe.MachineRecipeIndex;
import dev.mekenthalpy.recipe.RockGeneratingRecipe;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.ArrayList;
import java.util.Comparator;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

public final class EnvironmentalGeneratorTile extends EnthalpyConfigurableTile {
    public static final int WATER_PER_TICK = 250;
    public static final int BASE_TANK_CAPACITY = 4_000;
    private static final int WORK_SCALE = 1_000;
    private static final String WORK_KEY = "mekenthalpy_environment_work";
    private static final String RECIPE_KEY = "mekenthalpy_environment_recipe";
    private static final Comparator<MachineRecipeIndex.Entry<RockGeneratingRecipe>> RECIPE_ORDER =
            Comparator.<MachineRecipeIndex.Entry<RockGeneratingRecipe>>comparingInt(entry -> entry.holder().value().priority())
                    .thenComparing(entry -> entry.holder().value().below().isPresent());

    private final MachineRecipeIndex<RockGeneratingRecipe.Environment, RockGeneratingRecipe> recipes =
            new MachineRecipeIndex<>(RockGeneratingRecipe.TYPE, RockGeneratingRecipe.CODEC.codec());
    private IExtendedFluidTank tank;
    private OutputInventorySlot product;
    private int syncedCapacity = BASE_TANK_CAPACITY;
    private int work;
    private int workRequired;
    private String recipeSignature = "";

    public EnvironmentalGeneratorTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var output = variant().output();
        if (isWater()) {
            configComponent.setupOutputConfig(output, tank).setDataType(DataType.OUTPUT, RelativeSide.BACK);
        } else {
            configComponent.setupOutputConfig(output, product).setDataType(DataType.OUTPUT, RelativeSide.BACK);
        }
        configComponent.getConfig(output).setEjecting(true);
        ejectorComponent = new TileComponentEjector(this, () -> 0, () -> 1_000).setOutputData(configComponent, output);
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        if (!isWater()) {
            return super.getInitialFluidTanks(listener);
        }
        var holder = FluidTankHelper.forSideWithConfig(this);
        tank = holder.addTank(VariableCapacityFluidTank.output(this::waterCapacity, stack -> stack.is(Fluids.WATER), listener));
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        if (isWater()) {
            return super.getInitialInventory(listener);
        }
        var holder = InventorySlotHelper.forSideWithConfig(this);
        product = OutputInventorySlot.at(listener, 114, 36);
        holder.addSlot(product);
        return holder.build();
    }

    public EnvironmentalGeneratorBlocks.Variant variant() {
        return ((EnvironmentalGeneratorBlocks.GeneratorBlock) getBlockHolder().value()).variant();
    }

    public boolean isWater() {
        return variant() == EnvironmentalGeneratorBlocks.Variant.WATER;
    }

    public IExtendedFluidTank tank() {
        return tank;
    }

    private int waterCapacity() {
        return getLevel() instanceof ServerLevel ? MachineUpgrades.stats(this).deviceTankCapacity(BASE_TANK_CAPACITY)
                : Math.max(BASE_TANK_CAPACITY, syncedCapacity);
    }

    @Override
    protected boolean onUpdateServer() {
        boolean update = super.onUpdateServer();
        var world = (ServerLevel) getLevel();
        boolean generating = canFunction() && (isWater() ? collectWater(world) : extrudeRock(world));
        setActive(generating);
        return update;
    }

    private boolean collectWater(ServerLevel world) {
        if (tank.getNeeded() <= 0) {
            return false;
        }
        int sources = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var at = worldPosition.relative(side);
            if (world.isLoaded(at) && isSource(world.getBlockState(at), Blocks.WATER) && ++sources == 2) {
                int amount = MachineUpgrades.stats(this).deviceRate(WATER_PER_TICK);
                var remainder = tank.insert(new FluidStack(Fluids.WATER, amount), Action.EXECUTE, AutomationType.INTERNAL);
                return remainder.getAmount() < amount;
            }
        }
        return false;
    }

    private boolean extrudeRock(ServerLevel world) {
        boolean lava = false;
        var coolants = new ArrayList<BlockState>(4);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var at = worldPosition.relative(side);
            if (world.isLoaded(at)) {
                var state = world.getBlockState(at);
                if (state.is(Blocks.LAVA)) {
                    lava |= state.getFluidState().isSource();
                } else if (!state.is(Blocks.WATER) || state.getFluidState().isSource()) {
                    coolants.add(state);
                }
            }
        }
        if (!lava) {
            return false;
        }
        var environment = new RockGeneratingRecipe.Environment(coolants, world.getBlockState(worldPosition.below()));
        var match = recipes.entries(world).stream().filter(entry -> entry.holder().value().matches(environment, world))
                .max(RECIPE_ORDER).orElse(null);
        if (match == null) {
            return false;
        }
        if (!match.signature().equals(recipeSignature)) {
            recipeSignature = match.signature();
            work = 0;
            setChanged();
        }
        var recipe = match.holder().value();
        workRequired = recipe.ticks() * WORK_SCALE;
        var result = recipe.result();
        if (!product.insertItem(result, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return false;
        }
        int increment = MachineUpgrades.stats(this).deviceRate(workRequired / MekanismUtils.getTicks(this, recipe.ticks()));
        work += increment;
        if (work >= workRequired) {
            product.insertItem(result, Action.EXECUTE, AutomationType.INTERNAL);
            work = 0;
        }
        setChanged();
        return true;
    }

    private static boolean isSource(BlockState state, Block block) {
        return state.is(block) && state.getFluidState().isSource();
    }

    public double progress() {
        return workRequired == 0 ? 0 : (double) work / workRequired;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        if (isWater()) {
            menu.track(SyncableInt.create(this::waterCapacity, value -> syncedCapacity = value));
        } else {
            menu.track(SyncableInt.create(() -> work, value -> work = value));
            menu.track(SyncableInt.create(() -> workRequired, value -> workRequired = value));
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (work > 0 && !recipeSignature.isEmpty()) {
            tag.putInt(WORK_KEY, work);
            tag.putString(RECIPE_KEY, recipeSignature);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        work = Math.clamp(tag.getInt(WORK_KEY), 0, 72_000 * WORK_SCALE);
        recipeSignature = tag.getString(RECIPE_KEY);
    }
}
