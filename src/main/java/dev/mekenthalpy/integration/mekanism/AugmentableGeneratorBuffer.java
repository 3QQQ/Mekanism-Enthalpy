package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.LongSupplier;
import mekanism.api.IContentsListener;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.energy.VariableCapacityEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/** Preserves the addon's configured buffer size and stored FE across component changes. */
public final class AugmentableGeneratorBuffer extends VariableCapacityEnergyContainer implements AugmentableEnergyBuffer {
    private final TileEntityMekanism host;
    private long clientCapacity;
    private boolean restoring;

    public AugmentableGeneratorBuffer(TileEntityMekanism host, LongSupplier capacity, IContentsListener listener) {
        super(capacity, ConstantPredicates.alwaysTrue(), internalOnly, listener);
        this.host = host;
    }

    @Override
    public long getMaxEnergy() {
        long capacity = nativeCapacity();
        if (host.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && !host.isRemoved() && MachineUpgrades.hasInstalledParts(host)) {
            return MachineUpgrades.stats(host).energyCapacity(capacity);
        }
        return host.getLevel() != null && host.getLevel().isClientSide() && clientCapacity > 0 ? clientCapacity : capacity;
    }

    @Override
    public long nativeCapacity() {
        return super.getMaxEnergy();
    }

    @Override
    public long getNeeded() {
        return Math.max(0, super.getNeeded());
    }

    @Override
    protected long clampEnergy(long energy) {
        return restoring || energy <= getEnergy() || host.getLevel() != null && host.getLevel().isClientSide()
                ? energy : super.clampEnergy(energy);
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {
        restoring = true;
        try {
            super.deserializeNBT(registries, tag);
        } finally {
            restoring = false;
        }
    }

    @Override
    public void restoreEnergy(long energy) {
        restoring = true;
        try {
            setEnergy(energy);
        } finally {
            restoring = false;
        }
    }

    @Override
    public void trackCapacity(MekanismContainer menu) {
        menu.track(SyncableLong.create(this::getMaxEnergy, capacity -> clientCapacity = capacity));
    }
}
