package dev.mekenthalpy.integration.thermal;

import java.util.List;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.lib.multiblock.IMultiblock;
import mekanism.common.lib.multiblock.MultiblockData;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MekStructureParts {
    public static final String NBT_KEY = "mekenthalpy:parts";
    private static final TagKey<Block> PANELS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "multiblock_generators"));

    private final MultiblockData data;
    private MachineParts live;
    private CompoundTag saved = new CompoundTag();
    private double savedMultiplier = 1;
    private double savedWater = 1;
    private double savedGas = 1;

    public MekStructureParts(MultiblockData data) {
        this.data = data;
    }

    public static MachineParts find(BlockEntity tile) {
        if (!(tile instanceof IMultiblock<?> part) || !tile.getBlockState().is(PANELS) || !ThermalEndpoints.available()) {
            return null;
        }
        var data = part.getMultiblock();
        if (!data.isFormed() || data.inventoryID == null && (tile.getLevel() == null || !tile.getLevel().isClientSide)) {
            return null;
        }
        var host = kind(data);
        if (host == null) {
            return null;
        }
        var state = of(data);
        if (state.live == null) {
            state.live = MachineParts.forStructure(tile, host, state);
            state.live.deserializeNBT(state.saved);
            state.bindContainers();
        }
        return state.live;
    }

    public static MekComponentHost kind(MultiblockData data) {
        return switch (data.getClass().getName()) {
            case "mekanism.generators.common.content.fission.FissionReactorMultiblockData" -> MekComponentHost.STRUCTURE_COOLANT;
            case "mekanism.generators.common.content.fusion.FusionReactorMultiblockData",
                    "mekanism.generators.common.content.turbine.TurbineMultiblockData",
                    "com.jerry.generator_extras.common.content.naquadah.NaquadahReactorMultiblockData",
                    "igentuman.bfr.common.content.fusion.BFReactorMultiblockData" -> MekComponentHost.STRUCTURE_POWER;
            default -> null;
        };
    }

    public static MekStructureParts of(MultiblockData data) {
        return ((Carrier) data).mekenthalpy$structureParts();
    }

    public void restore(CompoundTag parts) {
        saved = parts.copy();
        savedMultiplier = ThermalEndpoints.available() ? MachineParts.savedCapacity(saved, kind(data) == MekComponentHost.STRUCTURE_POWER) : 1;
        savedWater = savedMultiplier > 1 ? savedMultiplier * MachineParts.savedBuffer(saved, true) : 1;
        savedGas = savedMultiplier > 1 ? savedMultiplier * MachineParts.savedBuffer(saved, false) : 1;
        if (live != null) {
            live.deserializeNBT(saved);
        }
        bindContainers();
    }

    public CompoundTag snapshot() {
        return live == null ? saved.copy() : live.serializeNBT();
    }

    private void bindContainers() {
        var host = kind(data);
        if (host == null) {
            return;
        }
        switch (host) {
            case STRUCTURE_POWER -> data.getEnergyContainers(null).forEach(this::bind);
            case STRUCTURE_COOLANT -> {
                if (data instanceof CoolantTanks tanks) {
                    bind(tanks.mekenthalpy$waterCoolant());
                    tanks.mekenthalpy$gasCoolants().forEach(this::bind);
                }
            }
            default -> { }
        }
    }

    private void bind(Object container) {
        if (MekComponentHost.unwrap(container) instanceof BoundContainer bound) {
            bound.mekenthalpy$bindStructure(this);
        }
    }

    public void changed() {
        data.markDirty();
    }

    boolean fitsWhenReduced(double current, double next) {
        if (data instanceof CoolantTanks tanks) {
            double ratio = next / current;
            return MekComponentHost.fluidFitsWhenReduced(tanks.mekenthalpy$waterCoolant(), ratio, next)
                    && tanks.mekenthalpy$gasCoolants().stream().allMatch(tank -> MekComponentHost.chemicalFitsWhenReduced(tank, ratio, next));
        }
        return MekComponentHost.energyFitsWhenReduced(data.getEnergyContainers(null), current, next);
    }

    boolean fitsBuffer(boolean fluid, double current, double next) {
        if (!(data instanceof CoolantTanks tanks)) {
            return false;
        }
        double ratio = next / current;
        return fluid ? MekComponentHost.fluidFitsWhenReduced(tanks.mekenthalpy$waterCoolant(), ratio, next)
                : tanks.mekenthalpy$gasCoolants().stream().allMatch(tank -> MekComponentHost.chemicalFitsWhenReduced(tank, ratio, next));
    }

    private double multiplier() {
        return live == null ? savedMultiplier : live.storageMultiplier();
    }

    public FloatingLong energyCapacity(FloatingLong base) {
        double multiplier = multiplier();
        return multiplier == 1 ? base : base.multiply(multiplier);
    }

    public int fluidCapacity(int base) {
        return (int) Math.min(Integer.MAX_VALUE, base * (live == null ? savedWater : live.fluidCapacityMultiplier()));
    }

    public long gasCapacity(long base) {
        return (long) Math.min(Long.MAX_VALUE, base * (live == null ? savedGas : live.chemicalCapacityMultiplier()));
    }

    public interface Carrier {
        MekStructureParts mekenthalpy$structureParts();
    }

    public interface CacheSnapshot {
        CompoundTag mekenthalpy$sharedSnapshot();
    }

    public interface BoundContainer {
        void mekenthalpy$bindStructure(MekStructureParts parts);
    }

    public interface CoolantTanks {
        VariableCapacityFluidTank mekenthalpy$waterCoolant();
        List<IGasTank> mekenthalpy$gasCoolants();
    }
}

