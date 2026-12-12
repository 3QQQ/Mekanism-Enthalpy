package dev.mekenthalpy.integration.thermal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.gas.IGasTank;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.math.FloatingLong;
import mekanism.common.capabilities.energy.MachineEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.registries.ForgeRegistries;

public enum MekComponentHost {
    PROCESSOR, GENERATOR, ENERGY_CUBE, FLUID_TANK, CHEMICAL_TANK, BIN,
    COMPACT_COOLANT, COMPACT_FUSION, COMPACT_TURBINE, STRUCTURE_POWER, STRUCTURE_COOLANT;

    private static final Set<String> PROCESSORS = Set.of("energized_smelter", "enrichment_chamber", "crusher",
            "osmium_compressor", "combiner", "purification_chamber", "chemical_injection_chamber", "metallurgic_infuser",
            "precision_sawmill");
    private static final Set<String> GENERATORS = Set.of("heat_generator", "bio_generator", "gas_burning_generator",
            "solar_generator", "advanced_solar_generator", "wind_generator");
    private static final Map<String, List<String>> STORAGE_TIERS = Map.of(
            "mekanism", List.of("basic_", "advanced_", "elite_", "ultimate_"),
            "evolvedmekanism", List.of("overclocked_", "quantum_", "dense_", "multiversal_"),
            "mekanism_extras", List.of("absolute_", "supreme_", "cosmic_", "infinite_"));
    private static final TagKey<Block> ADDON_PROCESSORS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_component_processors"));
    private static final TagKey<Block> ADDON_GENERATORS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_component_generators"));
    private static final TagKey<Block> FLUID_BUFFERS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "component_fluid_buffers"));
    private static final TagKey<Block> CHEMICAL_BUFFERS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "component_chemical_buffers"));
    private static final TagKey<Block> ADDON_COOLANT_HOSTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_component_coolant"));
    private static final String COMPACT_FISSION = "com.CompactMekanismMachines.common.tile.TileEntityCompactFissionReactor$";

    public static MekComponentHost find(BlockEntity blockEntity) {
        return find(blockEntity, ForgeRegistries.BLOCKS.getKey(blockEntity.getBlockState().getBlock()));
    }

    static MekComponentHost find(BlockEntity tile, ResourceLocation id) {
        if (!(tile instanceof TileEntityMekanism) || id == null) {
            return null;
        }
        String path = id.getPath();
        if (tile instanceof CompactFusionCoolant && id.getNamespace().equals("compactmekanismmachinesplus")
                && path.equals("compact_fusion_reactor")) {
            return COMPACT_FUSION;
        }
        if (id.getNamespace().equals("compactmekanismmachines") && path.equals("compact_industrial_turbine")) {
            return COMPACT_TURBINE;
        }
        if (tile.getBlockState().is(ADDON_COOLANT_HOSTS)) {
            return COMPACT_COOLANT;
        }
        if (id.getNamespace().equals("mekanismgenerators") && GENERATORS.contains(path) || tile.getBlockState().is(ADDON_GENERATORS)) {
            return GENERATOR;
        }
        if ((id.getNamespace().equals("mekanism") && (tile instanceof TileEntityFactory<?> || PROCESSORS.contains(path)))
                || tile.getBlockState().is(ADDON_PROCESSORS) || tile instanceof NativeMagicHost && id.getNamespace().equals("mekanism_magic")) {
            return PROCESSOR;
        }
        return storageKind(id);
    }

    public static MekComponentHost storageKind(ResourceLocation id) {
        var tiers = id == null ? null : STORAGE_TIERS.get(id.getNamespace());
        if (tiers == null) {
            return null;
        }
        String path = id.getPath();
        if (finite(tiers, path, "energy_cube")) {
            return ENERGY_CUBE;
        }
        if (finite(tiers, path, "fluid_tank")) {
            return FLUID_TANK;
        }
        if (finite(tiers, path, "chemical_tank")) {
            return CHEMICAL_TANK;
        }
        return finite(tiers, path, "bin") ? BIN : null;
    }

    private static boolean finite(List<String> tiers, String path, String suffix) {
        return tiers.stream().anyMatch(tier -> path.equals(tier + suffix));
    }

    public boolean supportsCoil() {
        return this == PROCESSOR || this == GENERATOR || this == ENERGY_CUBE
                || this == COMPACT_FUSION || this == COMPACT_TURBINE || this == STRUCTURE_POWER;
    }

    boolean supportsBuffer(BlockEntity tile, boolean fluid) {
        return switch (this) {
            case FLUID_TANK, COMPACT_TURBINE -> fluid;
            case CHEMICAL_TANK -> !fluid;
            case COMPACT_COOLANT, STRUCTURE_COOLANT, COMPACT_FUSION -> true;
            case PROCESSOR, GENERATOR -> tile.getBlockState().is(fluid ? FLUID_BUFFERS : CHEMICAL_BUFFERS);
            default -> false;
        };
    }

    boolean fitsBuffer(TileEntityMekanism tile, boolean fluid, double current, double next) {
        double ratio = next / current;
        if (this == COMPACT_FUSION) {
            var reactor = (CompactFusionCoolant) tile;
            return fluid ? fluidFitsWhenReduced(reactor.mekenthalpy$water(), ratio, next)
                    : chemicalFitsWhenReduced(reactor.mekenthalpy$steam(), ratio, next);
        }
        if (fluid) {
            return tile.getFluidTanks(null).stream().filter(tank -> this != COMPACT_COOLANT || compactWaterTank(tank))
                    .allMatch(tank -> fluidFitsWhenReduced(tank, ratio, next));
        }
        return chemicalTanks(tile).stream().filter(tank -> this != COMPACT_COOLANT || compactGasTank(tank))
                .allMatch(tank -> chemicalFitsWhenReduced(tank, ratio, next));
    }

    boolean expandsWorkingTanks(BlockEntity tile) {
        return this == COMPACT_FUSION || this == COMPACT_TURBINE
                || tile.getBlockState().is(FLUID_BUFFERS) || tile.getBlockState().is(CHEMICAL_BUFFERS);
    }

    public void bindContainers(TileEntityMekanism tile) {
        switch (this) {
            case ENERGY_CUBE -> bindEnergy(tile);
            case PROCESSOR, GENERATOR -> {
                bindEnergy(tile);
                if (tile.getBlockState().is(FLUID_BUFFERS)) {
                    tile.getFluidTanks(null).forEach(tank -> bind(tank, tile));
                }
                if (tile.getBlockState().is(CHEMICAL_BUFFERS)) {
                    chemicalTanks(tile).forEach(tank -> bind(tank, tile));
                }
            }
            case COMPACT_FUSION -> {
                bindEnergy(tile);
                var coolant = (CompactFusionCoolant) tile;
                bind(coolant.mekenthalpy$water(), tile);
                bind(coolant.mekenthalpy$steam(), tile);
            }
            case COMPACT_TURBINE -> {
                bindEnergy(tile);
                tile.getFluidTanks(null).forEach(tank -> bind(tank, tile));
            }
            case FLUID_TANK -> tile.getFluidTanks(null).forEach(tank -> bind(tank, tile));
            case CHEMICAL_TANK -> chemicalTanks(tile).forEach(tank -> bind(tank, tile));
            case COMPACT_COOLANT -> {
                tile.getFluidTanks(null).stream().filter(MekComponentHost::compactWaterTank).forEach(tank -> bind(tank, tile));
                tile.getGasTanks(null).stream().filter(MekComponentHost::compactGasTank).forEach(tank -> bind(tank, tile));
            }
            case BIN -> tile.getInventorySlots(null).forEach(slot -> bind(slot, tile));
            default -> { }
        }
    }

    private static void bindEnergy(TileEntityMekanism tile) {
        tile.getEnergyContainers(null).stream().filter(container -> !(container instanceof MachineEnergyContainer<?>))
                .forEach(container -> bind(container, tile));
    }

    boolean fitsWhenReduced(TileEntityMekanism tile, double currentMultiplier, double nextMultiplier) {
        if (supportsCoil() && !energyFitsWhenReduced(tile.getEnergyContainers(null), currentMultiplier, nextMultiplier)) {
            return false;
        }
        double ratio = nextMultiplier / currentMultiplier;
        return switch (this) {
            case ENERGY_CUBE -> true;
            case PROCESSOR, GENERATOR -> workingBuffersFitWhenReduced(tile, nextMultiplier);
            case COMPACT_FUSION -> fusionCoolantFitsWhenReduced(tile, nextMultiplier);
            case COMPACT_TURBINE, FLUID_TANK -> fluidBuffersFitWhenReduced(tile, nextMultiplier);
            case CHEMICAL_TANK -> chemicalTanks(tile).stream()
                    .allMatch(tank -> chemicalFitsWhenReduced(tank, ratio, nextMultiplier));
            case COMPACT_COOLANT -> tile.getFluidTanks(null).stream().filter(MekComponentHost::compactWaterTank)
                    .allMatch(tank -> fluidFitsWhenReduced(tank, ratio, nextMultiplier))
                    && tile.getGasTanks(null).stream().filter(MekComponentHost::compactGasTank)
                            .allMatch(tank -> chemicalFitsWhenReduced(tank, ratio, nextMultiplier));
            case BIN -> tile.getInventorySlots(null).stream()
                    .allMatch(slot -> slot.getCount() <= reducedCapacity(slot, slot.getLimit(slot.getStack()),
                            Integer.MAX_VALUE, ratio, nextMultiplier));
            default -> false;
        };
    }

    static boolean energyFitsWhenReduced(List<IEnergyContainer> containers, double current, double next) {
        // FloatingLong rounds a 1/6 ratio to four decimal places. Scale the original capacity instead.
        return containers.stream().noneMatch(container ->
                container.getEnergy().greaterThan(container.getMaxEnergy().divide(current).multiply(next)));
    }

    private static boolean workingBuffersFitWhenReduced(TileEntityMekanism tile, double nextMultiplier) {
        var state = tile.getBlockState();
        if (state.is(FLUID_BUFFERS) && !fluidBuffersFitWhenReduced(tile, nextMultiplier)) {
            return false;
        }
        if (state.is(CHEMICAL_BUFFERS)) {
            double ratio = nextMultiplier / contentMultiplier(tile);
            return chemicalTanks(tile).stream().allMatch(tank -> chemicalFitsWhenReduced(tank, ratio, nextMultiplier));
        }
        return true;
    }

    private static boolean fusionCoolantFitsWhenReduced(TileEntityMekanism tile, double nextMultiplier) {
        var coolant = (CompactFusionCoolant) tile;
        double coolantRatio = nextMultiplier / contentMultiplier(tile);
        return fluidFitsWhenReduced(coolant.mekenthalpy$water(), coolantRatio, nextMultiplier)
                && chemicalFitsWhenReduced(coolant.mekenthalpy$steam(), coolantRatio, nextMultiplier);
    }

    private static boolean fluidBuffersFitWhenReduced(TileEntityMekanism tile, double nextMultiplier) {
        double fluidRatio = nextMultiplier / contentMultiplier(tile);
        return tile.getFluidTanks(null).stream().allMatch(tank -> fluidFitsWhenReduced(tank, fluidRatio, nextMultiplier));
    }

    static boolean fluidFitsWhenReduced(IExtendedFluidTank tank, double ratio, double nextMultiplier) {
        return tank.getFluidAmount() <= reducedCapacity(tank, tank.getCapacity(), Integer.MAX_VALUE, ratio, nextMultiplier);
    }

    static boolean chemicalFitsWhenReduced(IChemicalTank<?, ?> tank, double ratio, double nextMultiplier) {
        return tank.getStored() <= reducedCapacity(tank, tank.getCapacity(), Long.MAX_VALUE, ratio, nextMultiplier);
    }

    private static List<IChemicalTank<?, ?>> chemicalTanks(TileEntityMekanism tile) {
        var tanks = new ArrayList<IChemicalTank<?, ?>>();
        tanks.addAll(tile.getGasTanks(null));
        tanks.addAll(tile.getInfusionTanks(null));
        tanks.addAll(tile.getPigmentTanks(null));
        tanks.addAll(tile.getSlurryTanks(null));
        return tanks;
    }

    private static boolean compactWaterTank(Object tank) {
        return unwrap(tank).getClass().getName().equals(COMPACT_FISSION + "CoolantFluidTank");
    }

    private static boolean compactGasTank(Object tank) {
        String type = unwrap(tank).getClass().getName();
        return type.equals(COMPACT_FISSION + "CoolantGasTank") || type.equals(COMPACT_FISSION + "HeatedCoolantTank");
    }

    private static long reducedCapacity(Object tank, long currentCapacity, long maximum, double ratio, double nextMultiplier) {
        if (unwrap(tank) instanceof NativeCapacity nativeCapacity) {
            if (nativeCapacity instanceof OwnedContainer owned) {
                nextMultiplier *= HoldingSupport.factor(HoldingSupport.level(owned.mekenthalpy$componentHost()));
            }
            // Recover the unscaled capacity even when the enlarged tank reached its storage limit.
            long base = nativeCapacity.mekenthalpy$baseCapacity();
            return nextMultiplier == 1 ? base : (long) Math.min(maximum, base * nextMultiplier);
        }
        return (long) (currentCapacity * ratio);
    }

    public interface NativeCapacity {
        long mekenthalpy$baseCapacity();
    }

    public interface CompactFusionCoolant {
        IExtendedFluidTank mekenthalpy$water();
        IGasTank mekenthalpy$steam();
    }

    public interface NativeMagicHost {
    }

    private static void bind(Object container, TileEntityMekanism tile) {
        if (unwrap(container) instanceof OwnedContainer owned) {
            owned.mekenthalpy$setComponentHost(tile);
        }
    }

    static Object unwrap(Object container) {
        while (container instanceof WrappedTank wrapper) {
            container = wrapper.mekenthalpy$contentsTank();
        }
        return container;
    }

    public interface WrappedTank {
        IChemicalTank<?, ?> mekenthalpy$contentsTank();
    }

    public interface OwnedContainer {
        void mekenthalpy$setComponentHost(TileEntityMekanism tile);

        TileEntityMekanism mekenthalpy$componentHost();
    }

    public static double multiplier(TileEntityMekanism tile) {
        var parts = MachineParts.get(tile);
        return (parts == null ? 1 : parts.storageMultiplier()) * HoldingSupport.factor(HoldingSupport.level(tile));
    }

    public static FloatingLong outputRate(TileEntityMekanism cube, FloatingLong nativeRate) {
        var parts = MachineParts.get(cube);
        return parts != null && parts.transferMultiplier() != 1 ? nativeRate.multiply(parts.transferMultiplier()) : nativeRate;
    }

    public static FloatingLong energyCapacity(TileEntityMekanism tile, FloatingLong capacity) {
        double multiplier = multiplier(tile);
        return multiplier == 1 ? capacity : capacity.multiply(multiplier);
    }

    private static double contentMultiplier(TileEntityMekanism tile) {
        var parts = MachineParts.get(tile);
        return parts == null ? 1 : parts.contentCapacityMultiplier();
    }

    public static int intCapacity(TileEntityMekanism tile, int capacity) {
        int expanded = (int) Math.min(Integer.MAX_VALUE, capacity * contentMultiplier(tile));
        return HoldingSupport.scale(expanded, HoldingSupport.level(tile));
    }

    public static int fluidCapacity(TileEntityMekanism tile, int capacity) {
        var parts = MachineParts.get(tile);
        double boost = parts == null ? 1 : parts.fluidCapacityMultiplier();
        return HoldingSupport.scale((int) Math.min(Integer.MAX_VALUE, capacity * boost), HoldingSupport.level(tile));
    }

    public static long longCapacity(TileEntityMekanism tile, long capacity) {
        var parts = MachineParts.get(tile);
        double boost = parts == null ? 1 : parts.chemicalCapacityMultiplier();
        long expanded = boost == 1 ? capacity : (long) Math.min(Long.MAX_VALUE, capacity * boost);
        return HoldingSupport.scale(expanded, HoldingSupport.level(tile));
    }
}

