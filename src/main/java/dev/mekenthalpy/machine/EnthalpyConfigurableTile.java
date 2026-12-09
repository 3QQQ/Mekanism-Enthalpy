package dev.mekenthalpy.machine;

import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.tile.prefab.TileEntityConfigurableMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public abstract class EnthalpyConfigurableTile extends TileEntityConfigurableMachine implements MachineUpgrades.FluidCapacityHost {
    private static final String AUTO_SORT = "mekenthalpy_auto_sort";
    private boolean sorting;

    protected EnthalpyConfigurableTile(Holder<Block> block, BlockPos pos, BlockState state) {
        super(block, pos, state);
    }

    @Override
    public final boolean supportsProcessingFluidCapacity() {
        return getFluidTanks(null).stream().anyMatch(tank -> tank instanceof AugmentableFluidTank);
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
        return switch (getConfigurationDataType()) {
            case ColdFormerBlocks.FormerBlock ignored -> type instanceof ColdFormerBlocks.FormerBlock;
            case FluidTransposerBlocks.TransposerBlock ignored -> type instanceof FluidTransposerBlocks.TransposerBlock;
            case FractionatorBlocks.FractionatorBlock ignored -> type instanceof FractionatorBlocks.FractionatorBlock;
            case InductionReclaimerBlocks.ReclaimerBlock ignored -> type instanceof InductionReclaimerBlocks.ReclaimerBlock;
            case OrganicInfuserBlocks.InfuserBlock ignored -> type instanceof OrganicInfuserBlocks.InfuserBlock;
            case RockMelterBlocks.MelterBlock ignored -> type instanceof RockMelterBlocks.MelterBlock;
            case SolidProcessorBlocks.ProcessorBlock processor -> type instanceof SolidProcessorBlocks.ProcessorBlock other
                    && processor.variant().kind() == other.variant().kind();
            case WetSieveBlocks.SieveBlock ignored -> type instanceof WetSieveBlocks.SieveBlock;
            default -> false;
        };
    }
}
