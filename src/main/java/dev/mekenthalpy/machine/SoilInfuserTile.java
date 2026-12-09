package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.crop.FertileSoil;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.util.MekanismUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class SoilInfuserTile extends EnthalpyConfigurableTile implements MachineUpgrades.RadialHost {
    public static final long GROWTH_COST = 80;
    private static final int BASE_INTERVAL = 20;
    private static final TagKey<Block> SOIL = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "infusable_soils"));
    private AugmentableMachineEnergy<SoilInfuserTile> energy;
    private EnergyInventorySlot chargingSlot;
    private long energyUsed;

    SoilInfuserTile(BlockPos pos, BlockState state) {
        super(state.getBlockHolder(), pos, state);
        var input = configComponent.setupInputConfig(TransmissionType.ENERGY, energy);
        input.setDataType(DataType.INPUT, RelativeSide.BACK);
        input.setDataType(DataType.INPUT, RelativeSide.BOTTOM);
        var items = configComponent.getConfig(TransmissionType.ITEM);
        items.addSlotInfo(DataType.ENERGY, new InventorySlotInfo(true, true, chargingSlot));
        items.setDataType(DataType.ENERGY, RelativeSide.RIGHT);
        ejectorComponent = new TileComponentEjector(this);
    }

    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener) {
        var holder = EnergyContainerHelper.forSideWithConfig(this);
        energy = new AugmentableMachineEnergy<>(this, listener);
        holder.addContainer(energy);
        return holder.build();
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        chargingSlot = EnergyInventorySlot.fillOrConvert(energy, this::getLevel, listener, 80, 34);
        holder.addSlot(chargingSlot);
        return holder.build();
    }

    public AugmentableMachineEnergy<SoilInfuserTile> energy() {
        return energy;
    }

    public long energyUsed() {
        return energyUsed;
    }

    @Override
    public void addContainerTrackers(MekanismContainer menu) {
        super.addContainerTrackers(menu);
        menu.track(SyncableLong.create(this::energyUsed, value -> energyUsed = value));
    }

    @Override
    protected boolean onUpdateServer() {
        boolean update = super.onUpdateServer();
        energyUsed = 0;
        chargingSlot.fillContainerOrConvert();
        long cost = energy.getEnergyPerTick();
        if (!canFunction() || energy.getEnergy() < cost) {
            setActive(false);
            return update;
        }
        var stats = MachineUpgrades.stats(this);
        int interval = Math.ceilDiv(MekanismUtils.getTicks(this, BASE_INTERVAL) * 1_000, stats.deviceRate(1_000));
        var world = (ServerLevel) getLevel();
        if (Math.floorMod(world.getGameTime() + worldPosition.asLong(), interval) == 0) {
            setActive(advanceCrops(world, workArea(stats.areaRadiusBonus()), cost));
        }
        return update;
    }

    @Override
    public WorkArea workArea(int radiusBonus) {
        return WorkArea.around(worldPosition.above(), 1 + radiusBonus, 1, 1);
    }

    private boolean advanceCrops(ServerLevel world, WorkArea area, long cost) {
        boolean grew = false;
        for (var crop : area.blocks()) {
            if (energy.getEnergy() < cost) {
                break;
            }
            var soil = crop.below();
            if (!world.isLoaded(soil) || !world.getBlockState(soil).is(SOIL)) {
                continue;
            }
            var before = world.getBlockState(crop);
            if (!before.isRandomlyTicking() || !FertileSoil.isGrowingCrop(before)) {
                continue;
            }
            long reserved = energy.extract(cost, Action.EXECUTE, AutomationType.INTERNAL);
            if (reserved != cost) {
                energy.refund(reserved);
                break;
            }
            try {
                before.randomTick(world, crop, world.random);
            } finally {
                if (advancedAge(before, world.getBlockState(crop))) {
                    grew = true;
                    energyUsed += reserved;
                } else {
                    energy.refund(reserved);
                }
            }
        }
        return grew;
    }

    private static boolean advancedAge(BlockState before, BlockState after) {
        if (!after.is(before.getBlock())) {
            return false;
        }
        if (before.getBlock() instanceof CropBlock crop) {
            return crop.getAge(after) > crop.getAge(before);
        }
        return before.getBlock() instanceof StemBlock && after.getValue(StemBlock.AGE) > before.getValue(StemBlock.AGE);
    }
}
