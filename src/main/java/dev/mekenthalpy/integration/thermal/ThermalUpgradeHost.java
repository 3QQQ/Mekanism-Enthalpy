package dev.mekenthalpy.integration.thermal;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import mekanism.api.Upgrade;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.EnumUtils;
import mekanism.common.util.UpgradeUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Mekanism requires a tile to own its upgrade component. This detached host is never placed or
 * ticked as a machine. The Thermal block owns persistence, permission checks and processing.
 */
public final class ThermalUpgradeHost extends TileEntityMekanism implements Upgrade.IUpgradeInfoHandler {
    private final EnumMap<Upgrade, SyncableInt> counts = new EnumMap<>(Upgrade.class);
    private final SyncableInt ticks;
    @Nullable private final MachineParts owner;
    @Nullable private final BlockEntity thermalTile;

    public ThermalUpgradeHost(int supported, @Nullable MachineParts owner, @Nullable BlockEntity thermalTile) {
        super(MekanismBlocks.ENERGIZED_SMELTER, BlockPos.ZERO, MekanismBlocks.ENERGIZED_SMELTER.getBlock().defaultBlockState());
        this.owner = owner;
        this.thermalTile = thermalTile;
        var component = getComponent();
        for (int index = supported; index < MachineParts.FACTORY_UPGRADES; index++) {
            component.setSupported(MachineParts.thermalUpgrade(index), false);
        }
        // The native tracker lists installation ticks first, then the supported upgrades in enum order.
        var trackers = component.getSpecificSyncableData().iterator();
        ticks = (SyncableInt) trackers.next();
        for (var type : EnumUtils.UPGRADES) {
            if (component.supports(type)) {
                counts.put(type, (SyncableInt) trackers.next());
            }
        }
    }

    @Override
    public Set<Upgrade> getSupportedUpgrade() {
        return EnumSet.of(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING);
    }

    @Override
    public void recalculateUpgrades(Upgrade upgrade) {
        if (owner != null) {
            owner.nativeUpgradeChanged(upgrade);
        }
    }

    @Override
    public void onContentsChanged() {
        if (thermalTile != null) {
            thermalTile.setChanged();
        }
    }

    @Override
    public void sendUpdatePacket() {
        // In particular, muffling updates belong to the real Thermal block and its menu.
        onContentsChanged();
    }

    public void syncCount(int index, int count) {
        counts.get(MachineParts.thermalUpgrade(index)).set(count);
    }

    public int progress() {
        return (int) Math.round(getComponent().getScaledUpgradeProgress() * 1_000);
    }

    public void syncProgress(int progress) {
        ticks.set(progress * 20 / 1_000);
    }

    @Override
    public List<Component> getInfo(Upgrade upgrade) {
        return upgrade == Upgrade.MUFFLING ? List.of() : UpgradeUtils.getMultScaledInfo(this, upgrade);
    }
}
