package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.machine.AquaticEntanglerTile;
import dev.mekenthalpy.machine.BatchComposterTile;
import dev.mekenthalpy.machine.ColdFormerTile;
import dev.mekenthalpy.machine.CollectorTile;
import dev.mekenthalpy.machine.CombustionDynamoTile;
import dev.mekenthalpy.machine.EnvironmentalGeneratorTile;
import dev.mekenthalpy.machine.ExperienceCondenserTile;
import dev.mekenthalpy.machine.FractionatorTile;
import dev.mekenthalpy.machine.HigherFactories;
import dev.mekenthalpy.machine.HiveHopperTile;
import dev.mekenthalpy.machine.FluidTransposerTile;
import dev.mekenthalpy.machine.InductionReclaimerTile;
import dev.mekenthalpy.machine.OrganicInfuserTile;
import dev.mekenthalpy.machine.PotionDiffuserTile;
import dev.mekenthalpy.machine.RockMelterTile;
import dev.mekenthalpy.machine.SolidProcessorTile;
import dev.mekenthalpy.machine.SoilInfuserTile;
import dev.mekenthalpy.machine.WetSieveTile;
import dev.mekenthalpy.machine.WorkbenchTile;
import dev.mekenthalpy.mixin.NativeFactoryTimingAccessor;
import dev.mekenthalpy.mixin.NativeProgressTimingAccessor;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import dev.mekenthalpy.miner.MinerBridge;
import dev.mekenthalpy.upgrade.NativeFactoryWork;
import java.util.List;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.Mekanism;
import mekanism.common.attachments.containers.energy.AttachedEnergy;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityFactory;
import mekanism.common.tile.factory.TileEntityItemStackChemicalToItemStackFactory;
import mekanism.common.tile.factory.TileEntitySawingFactory;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeFactoryType;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.content.blocktype.FactoryType;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.machine.TileEntityEnergizedSmelter;
import mekanism.common.tile.machine.TileEntityDigitalMiner;
import mekanism.common.tile.machine.TileEntityChemicalInjectionChamber;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import mekanism.common.tile.machine.TileEntityOsmiumCompressor;
import mekanism.common.tile.machine.TileEntityPrecisionSawmill;
import mekanism.common.tile.machine.TileEntityPurificationChamber;
import mekanism.common.tile.prefab.TileEntityProgressMachine;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class MekanismMachineSupport {
    private static final Set<String> NATIVE_FACTORY_FAMILIES = Set.of("smelting", "enriching", "crushing", "compressing", "combining",
            "purifying", "injecting", "infusing", "sawing");
    private static final TagKey<Block> ADDON_PROCESSING_MACHINES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_processing_machines"));
    private static final TagKey<Block> ADDON_PROCESSING_FACTORIES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_processing_factories"));
    private static final TagKey<Block> ADDON_ADVANCED_FACTORIES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "addon_advanced_factories"));
    private static final TagKey<Block> MAGIC_FACTORIES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("mekenthalpy", "magic_factories"));
    private MekanismMachineSupport() {
    }

    public static boolean supports(BlockEntity tile) {
        return tile instanceof FractionatorTile || tile instanceof OrganicInfuserTile || tile instanceof FluidTransposerTile
                || tile instanceof InductionReclaimerTile || tile instanceof RockMelterTile || tile instanceof WetSieveTile
                || tile instanceof ColdFormerTile || tile instanceof SolidProcessorTile || tile instanceof CombustionDynamoTile
                || tile instanceof EnvironmentalGeneratorTile || tile instanceof HiveHopperTile
                || tile instanceof AquaticEntanglerTile || tile instanceof BatchComposterTile || tile instanceof SoilInfuserTile
                || tile instanceof CollectorTile
                || tile instanceof PotionDiffuserTile || tile instanceof ExperienceCondenserTile
                || tile instanceof WorkbenchTile
                || isNativeUpgradeHost(tile);
    }

    public static boolean isNativeUpgradeHost(BlockEntity tile) {
        return isNativeItemProcessor(tile) || tile instanceof TileEntityPrecisionSawmill
                || tile instanceof TileEntityDigitalMiner
                || isNativeFactory(tile) || tile instanceof ForeignFactoryTiming || isNativeChemicalMachine(tile) || NativeStorageHolding.supports(tile)
                || isAddonProcessingMachine(tile) || tile instanceof AddonAdvancedFactory || tile instanceof MagicMachineHost
                || tile instanceof NativeGenerator || tile instanceof MachineUpgrades.ReactorCoolantHost
                || MultiblockGeneratorSupport.isPart(tile);
    }

    public static boolean isNativeItemProcessor(BlockEntity tile) {
        return tile instanceof TileEntityEnergizedSmelter || NativeItemFactory.isSingle(tile.getBlockState());
    }

    public static boolean isAddonProcessingMachine(BlockEntity tile) {
        return tile instanceof CustomMachineHost
                || tile instanceof TileEntityProgressMachine<?> && tile.getBlockState().is(ADDON_PROCESSING_MACHINES);
    }

    public static boolean isNativeEnergyCube(BlockEntity tile) {
        return tile instanceof TileEntityMekanism && NativeStorageHolding.supportsEnergyCube(tile.getBlockState().getBlock().asItem());
    }

    public static boolean isNativeChemicalMachine(BlockEntity tile) {
        return (tile instanceof TileEntityOsmiumCompressor || tile instanceof TileEntityPurificationChamber
                || tile instanceof TileEntityChemicalInjectionChamber || tile instanceof TileEntityMetallurgicInfuser)
                && ((TileEntityMekanism) tile).getBlockHolder().unwrapKey()
                        .filter(key -> key.location().getNamespace().equals(Mekanism.MODID)).isPresent();
    }

    public static boolean supportsChemicalCapacity(BlockEntity tile) {
        return NativeStorageHolding.kind(tile) == NativeStorageHolding.Kind.CHEMICAL || isNativeChemicalMachine(tile)
                || tile instanceof TileEntityItemStackChemicalToItemStackFactory && isNativeFactory(tile)
                || (tile instanceof ForeignFactoryTiming || tile instanceof NativeGenerator || tile instanceof MachineUpgrades.ReactorCoolantHost
                        || isAddonProcessingMachine(tile))
                && tile instanceof TileEntityMekanism machine
                && machine.getChemicalTanks(null).stream().anyMatch(AugmentableChemicalTank.class::isInstance);
    }

    public static boolean isNativeSawing(BlockEntity tile) {
        return tile instanceof TileEntityPrecisionSawmill || tile instanceof TileEntitySawingFactory && isNativeFactory(tile);
    }

    public static boolean isNativeSmelting(BlockEntity tile) {
        if (tile instanceof TileEntityEnergizedSmelter) {
            return true;
        }
        var factory = Attribute.get(tile.getBlockState(), AttributeFactoryType.class);
        return isNativeFactory(tile) && factory != null && factory.getFactoryType() == FactoryType.SMELTING;
    }

    public static boolean isNativeFactory(BlockEntity tile) {
        return tile instanceof TileEntityFactory<?> factory && factory.getBlockHolder().unwrapKey()
                .filter(key -> key.location().getNamespace().equals(Mekanism.MODID)
                        || key.location().getNamespace().equals("evolvedmekanism") || tile instanceof MagicMachineHost).isPresent();
    }

    public static ResourceLocation factoryRuleParent(BlockEntity tile) {
        var higher = HigherFactories.extension(tile.getBlockState().getBlock());
        if (higher != null) return higher.parent();
        var block = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
        if (!(tile instanceof ForeignFactoryTiming) && !(isNativeFactory(tile) && block.getNamespace().equals("evolvedmekanism"))) {
            return null;
        }
        String family = factoryFamily(block.getPath());
        return NATIVE_FACTORY_FAMILIES.contains(family) ? Mekanism.rl("ultimate_" + family + "_factory") : null;
    }

    public static boolean supportsAddonTierDestination(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return GeneratorUpgradeData.isTieredFamily(state) && !GeneratorUpgradeData.isCreative(state) || NativeStorageHolding.supports(state.getBlock().asItem())
                || state.is(ADDON_PROCESSING_FACTORIES) || state.is(ADDON_ADVANCED_FACTORIES) || state.is(MAGIC_FACTORIES)
                || NATIVE_FACTORY_FAMILIES.contains(factoryFamily(id.getPath()))
                && (id.getNamespace().equals(Mekanism.MODID) || id.getNamespace().equals("evolvedmekanism")
                        || id.getNamespace().equals("mekanism_extras"));
    }

    private static String factoryFamily(String path) {
        int start = path.indexOf('_') + 1;
        int end = path.length() - "_factory".length();
        return path.endsWith("_factory") && start < end ? path.substring(start, end) : "";
    }

    public static boolean isFactory(BlockEntity tile) {
        if (isNativeFactory(tile) || tile instanceof ForeignFactoryTiming || tile instanceof AddonAdvancedFactory) {
            return true;
        }
        var tier = Attribute.get(tile.getBlockState(), AttributeTier.class);
        return supports(tile) && (tier != null && tier.tier() instanceof FactoryTier || HigherFactories.extension(tile.getBlockState().getBlock()) != null);
    }

    public static boolean needsCarrying(TileEntityMekanism tile) {
        var processing = NativeProcessingExperience.find(tile);
        var energy = firstEnergy(tile);
        return MachineUpgrades.hasInstalledParts(tile) || MachineUpgrades.carriesProcessingProfile(tile)
                || tile instanceof MinerBridge bridge && bridge.mekenthalpy$miner().hasSettings()
                || processing != null && processing.hasBalance()
                || NativeStorageHolding.supports(tile) && !NativeStorageHolding.enchantments(tile).isEmpty()
                || energy instanceof AugmentableEnergyBuffer buffer && energy.getEnergy() > buffer.nativeCapacity();
    }

    public static int nativeProcessingBaseTicks(TileEntityMekanism tile) {
        if (tile instanceof NativeProgressTimingAccessor timing) {
            return timing.mekenthalpy$baseTicksRequired();
        }
        if (tile instanceof ForeignFactoryTiming timing) {
            return timing.mekenthalpy$baseTicks();
        }
        return tile instanceof TileEntityFactory<?> ? NativeFactoryTimingAccessor.mekenthalpy$baseTicksRequired() : 0;
    }

    public static boolean supportsProcessingBoost(BlockEntity tile) {
        if (tile instanceof MagicMachineHost) {
            return false;
        }
        return tile instanceof FractionatorTile || tile instanceof OrganicInfuserTile || tile instanceof FluidTransposerTile
                || tile instanceof InductionReclaimerTile || tile instanceof RockMelterTile || tile instanceof WetSieveTile
                || tile instanceof ColdFormerTile || tile instanceof SolidProcessorTile || isNativeFactory(tile) || tile instanceof ForeignFactoryTiming
                || tile instanceof TileEntityProgressMachine<?> && supports(tile);
    }

    public static boolean hasPaidProcessing(BlockEntity tile) {
        return switch (tile) {
            case FractionatorTile host -> anyPaid(host.lineCount(), host::progress);
            case OrganicInfuserTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case FluidTransposerTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case InductionReclaimerTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case RockMelterTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case WetSieveTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case ColdFormerTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case SolidProcessorTile host -> anyPaid(host.lineCount(), host::progressTicks);
            case ForeignFactoryTiming host -> host.mekenthalpy$hasPaidLine();
            case TileEntityProgressMachine<?> host -> host.getOperatingTicks() > 0;
            case TileEntityFactory<?> host -> anyPaid(host.tier.processes, host::getProgress);
            default -> false;
        };
    }

    private static boolean anyPaid(int lines, IntUnaryOperator progress) {
        for (int line = 0; line < lines; line++) {
            if (progress.applyAsInt(line) > 0) {
                return true;
            }
        }
        return false;
    }

    public static IEnergyContainer energy(TileEntityMekanism tile) {
        return tile.getEnergyContainers(null).getFirst();
    }

    @Nullable
    public static IEnergyContainer firstEnergy(TileEntityMekanism tile) {
        var containers = tile.getEnergyContainers(null);
        return containers.isEmpty() ? null : containers.getFirst();
    }

    public static void saveToDrop(TileEntityMekanism tile, ItemStack drop) {
        if (MultiblockGeneratorSupport.isPart(tile)) return;
        if (tile instanceof MinerBridge bridge) bridge.mekenthalpy$miner().saveToItem(drop);
        var processing = NativeProcessingExperience.find(tile);
        if (processing != null) {
            processing.saveToDrop(drop);
        }
        if (NativeStorageHolding.supports(tile) && !NativeStorageHolding.enchantments(tile).isEmpty()) {
            drop.set(DataComponents.ENCHANTMENTS, NativeStorageHolding.enchantments(tile));
        }
        long reserve = 0;
        AttachedEnergy attached = drop.get(MekanismDataComponents.ATTACHED_ENERGY.get());
        if (!isNativeEnergyCube(tile) && firstEnergy(tile) instanceof AugmentableEnergyBuffer buffer
                && attached != null && attached.containers().size() == 1) {
            long nativeCapacity = buffer.nativeCapacity();
            long stored = attached.containers().getFirst();
            if (stored > nativeCapacity) {
                reserve = stored - nativeCapacity;
                drop.set(MekanismDataComponents.ATTACHED_ENERGY.get(), new AttachedEnergy(List.of(nativeCapacity)));
            }
        }
        MachineUpgrades.writeCarriedParts(tile, drop, reserve);
        NativeFactoryWork.save(tile, drop);
    }

    public static void restoreFromItem(TileEntityMekanism tile, DataComponentMap input) {
        if (tile.getLevel() instanceof ServerLevel && !MultiblockGeneratorSupport.isPart(tile) && supports(tile)) {
            if (tile instanceof MinerBridge bridge && input.get(DataComponents.CUSTOM_DATA) != null) {
                bridge.mekenthalpy$miner().restore(input.get(DataComponents.CUSTOM_DATA));
            }
            var processing = NativeProcessingExperience.find(tile);
            if (processing != null) {
                processing.restoreFromItem(input);
            }
            long reserve = MachineUpgrades.restoreCarriedParts(tile, input);
            if (tile instanceof MinerBridge bridge && !bridge.mekenthalpy$miner().hasSettings()) {
                bridge.mekenthalpy$miner().bindingInstalled();
            }
            NativeFactoryWork.restore(tile, input);
            AttachedEnergy attached = input.get(MekanismDataComponents.ATTACHED_ENERGY.get());
            if ((reserve > 0 || isNativeEnergyCube(tile) && attached != null)
                    && firstEnergy(tile) instanceof AugmentableEnergyBuffer buffer) {
                long stored = attached != null && attached.containers().size() == 1 ? attached.containers().getFirst() : 0;
                buffer.restoreEnergy(stored + Math.min(reserve, Long.MAX_VALUE - stored));
            }
        }
    }

}
