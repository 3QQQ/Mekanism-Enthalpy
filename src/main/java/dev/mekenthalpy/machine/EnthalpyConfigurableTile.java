package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.RelativeSide;
import mekanism.api.SerializationConstants;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.prefab.TileEntityConfigurableMachine;
import mekanism.common.util.EnumUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public abstract class EnthalpyConfigurableTile extends TileEntityConfigurableMachine implements MachineUpgrades.FluidCapacityHost {
    private static final String AUTO_SORT = "mekenthalpy_auto_sort";
    private boolean sorting;
    private net.minecraft.core.BlockPos coolingSource;
    private long lastOffer = Long.MIN_VALUE, lastChecked = Long.MIN_VALUE;
    private int offeredChance, peakRounds, roundLimit = Integer.MAX_VALUE;

    final void offerCooling(ThermalMediatorTile source) {
        long now = getLevel().getGameTime();
        if (now != lastOffer || source.chance() > offeredChance) {
            coolingSource = source.getBlockPos().immutable();
            offeredChance = source.chance();
            lastOffer = now;
        }
    }

    protected final void tryCooling(long load, java.util.function.BooleanSupplier work) {
        if (coolingSource == null || !(getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        long now = level.getGameTime();
        if (lastChecked == now) return;
        lastChecked = now;
        if (now - lastOffer > 1 || !level.isLoaded(coolingSource)
                || !(level.getBlockEntity(coolingSource) instanceof ThermalMediatorTile source)) {
            coolingSource = null;
            return;
        }
        source.accelerate(load, work);
    }

    // The second pass runs only paid processing. It shares the existing server cap
    // with the first pass and never ticks inventory transfer, ejection or upgrades.
    protected final void processWithCooling(Runnable work, java.util.function.LongSupplier paid) {
        peakRounds = 0;
        work.run();
        if (coolingSource == null || paid.getAsLong() == 0) return;
        roundLimit = dev.mekenthalpy.config.UpgradeServerConfig.limits().maxProcessingOperationsPerTick() - peakRounds;
        try {
            if (roundLimit > 0) tryCooling(paid.getAsLong(), () -> {
                long before = paid.getAsLong();
                work.run();
                return paid.getAsLong() > before;
            });
        } finally {
            roundLimit = Integer.MAX_VALUE;
        }
    }

    final int roundLimit() { return roundLimit; }
    final void recordRounds(int paid) { peakRounds = Math.max(peakRounds, paid); }

    protected EnthalpyConfigurableTile(Holder<Block> block, BlockPos pos, BlockState state) {
        super(block, pos, state);
    }

    protected final boolean groupedFace(@Nullable Direction side) {
        if (side == null) return false;
        var type = getConfig().getConfig(TransmissionType.ITEM).getDataType(RelativeSide.fromDirections(getDirection(), side));
        return type == DataType.INPUT || type == DataType.INPUT_OUTPUT;
    }

    protected final int factoryLines(int original) {
        return HigherFactories.lines(getBlockHolder().value(), original);
    }

    protected final void setupEnergyInput(IEnergyContainer energy) {
        var config = configComponent.setupInputConfig(TransmissionType.ENERGY, energy);
        for (var side : EnumUtils.SIDES) {
            config.setDataType(DataType.INPUT, side);
        }
    }

    /** First slot that moves when factory lanes are inserted, or -1 when all indices are stable. */
    public int upgradeTailStart() {
        return -1;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (sorting) {
            builder.set(MekanismDataComponents.SORTING.get(), true);
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        sorting = supportsAutoSorting() && input.getOrDefault(MekanismDataComponents.SORTING.get(), false);
        var saved = input.get(MekanismDataComponents.SIDE_CONFIG);
        if (saved == null) {
            return;
        }
        // Mekanism's carried side configuration omits disabled faces.
        for (var entry : saved.configInfo().entrySet()) {
            var transmission = entry.getKey();
            var config = configComponent.getConfig(transmission);
            if (config == null) {
                continue;
            }
            for (var side : EnumUtils.SIDES) {
                if (entry.getValue().getDataType(side) == DataType.NONE && config.setDataType(DataType.NONE, side) && hasLevel()) {
                    configComponent.sideChanged(transmission, side);
                }
            }
        }
    }

    @Override
    public final boolean supportsProcessingFluidCapacity() {
        var tanks = getFluidTanks(null);
        return this instanceof MachineUpgrades.DeviceTankHost ? !tanks.isEmpty()
                : tanks.stream().anyMatch(tank -> tank instanceof AugmentableFluidTank);
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        if (supportsAutoSorting()) {
            menu.track(SyncableBoolean.create(this::isSorting, value -> sorting = value));
        }
        for (var tank : getFluidTanks(null)) {
            if (tank instanceof AugmentableFluidTank augmented) {
                augmented.trackCapacity(menu);
            }
        }
    }

    public final boolean supportsAutoSorting() {
        return switch (this) {
            case OrganicInfuserTile tile -> tile.lineCount() > 1;
            case FluidTransposerTile tile -> tile.lineCount() > 1;
            case InductionReclaimerTile tile -> tile.lineCount() > 1;
            case RockMelterTile tile -> tile.lineCount() > 1;
            case SolidProcessorTile tile -> tile.lineCount() > 1;
            case WetSieveTile tile -> tile.lineCount() > 1;
            default -> false;
        };
    }

    public final boolean isSorting() {
        return sorting;
    }

    public final void setSorting(boolean enabled) {
        if (supportsAutoSorting() && sorting != enabled) {
            sorting = enabled;
            markForSave();
        }
    }

    @Override
    public CompoundTag getConfigurationData(HolderLookup.Provider registries, Player player) {
        var data = super.getConfigurationData(registries, player);
        if (supportsAutoSorting()) {
            data.putBoolean(SerializationConstants.SORTING, sorting);
        }
        return data;
    }

    @Override
    public void setConfigurationData(HolderLookup.Provider registries, Player player, CompoundTag data) {
        super.setConfigurationData(registries, player, data);
        if (data.contains(SerializationConstants.SORTING, Tag.TAG_BYTE)) {
            setSorting(data.getBoolean(SerializationConstants.SORTING));
        }
    }

    @Override
    public void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (sorting) {
            tag.putBoolean(AUTO_SORT, true);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        sorting = supportsAutoSorting() && tag.getBoolean(AUTO_SORT);
    }

    @Override
    public boolean isConfigurationDataCompatible(Block type) {
        if (super.isConfigurationDataCompatible(type)) {
            return true;
        }
        return sameConfigurationFamily(getConfigurationDataType(), type);
    }

    public static boolean sameConfigurationFamily(Block target, Block type) {
        return switch (target) {
            case ColdFormerBlocks.FormerBlock ignored -> type instanceof ColdFormerBlocks.FormerBlock;
            case FluidTransposerBlocks.TransposerBlock ignored -> type instanceof FluidTransposerBlocks.TransposerBlock;
            case FractionatorBlocks.FractionatorBlock ignored -> type instanceof FractionatorBlocks.FractionatorBlock;
            case InductionReclaimerBlocks.ReclaimerBlock reclaimer -> type instanceof InductionReclaimerBlocks.ReclaimerBlock other
                    && reclaimer.variant().dryMilling() == other.variant().dryMilling();
            case OrganicInfuserBlocks.InfuserBlock ignored -> type instanceof OrganicInfuserBlocks.InfuserBlock;
            case RockMelterBlocks.MelterBlock ignored -> type instanceof RockMelterBlocks.MelterBlock;
            case SolidProcessorBlocks.ProcessorBlock processor -> type instanceof SolidProcessorBlocks.ProcessorBlock other
                    && processor.variant().kind() == other.variant().kind();
            case WetSieveBlocks.SieveBlock ignored -> type instanceof WetSieveBlocks.SieveBlock;
            default -> false;
        };
    }
}
