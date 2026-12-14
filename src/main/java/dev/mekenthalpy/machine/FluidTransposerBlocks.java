package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.AttributeEnergy;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeSideConfig;
import mekanism.common.block.attribute.AttributeSound;
import mekanism.common.block.attribute.AttributeTier;
import mekanism.common.block.attribute.AttributeUpgradeSupport;
import mekanism.common.block.attribute.AttributeUpgradeable;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.registries.MekanismSounds;
import mekanism.common.tier.FactoryTier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;

public final class FluidTransposerBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<FluidTransposerTile>> MENU =
            MENUS.register("fluid_transposer", FluidTransposerTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<FluidTransposerTile>> FACTORY_MENU =
            MENUS.register("fluid_transposing_factory", FluidTransposerTile.class,
                    (id, inventory, tile) -> FactoryGridLayout.FLUID_TRANSPOSING.createMenu(FluidTransposerBlocks.FACTORY_MENU, id, inventory, tile, tile.lineCount()));
    public static final BlockRegistryObject<TransposerBlock, BlockItem> BLOCK = Variant.MACHINE.block;

    private FluidTransposerBlocks() {
    }

    private static TransposerBlock createBlock(Variant variant) {
        Machine<FluidTransposerTile> machine = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy.fluid_transposer");
        machine.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY),
                new AttributeGui(() -> variant.tier == null ? MENU : FACTORY_MENU, null),
                new AttributeSound(MekanismSounds.ROTARY_CONDENSENTRATOR),
                new AttributeEnergy(() -> 40L, () -> 32_000L * variant.lines()),
                AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING));
        if (variant.tier != null) {
            machine.add(new AttributeTier<>(variant.tier));
        }
        if (variant != Variant.ULTIMATE) {
            machine.add(new AttributeUpgradeable(() -> Variant.values()[variant.ordinal() + 1].block));
        }
        return new TransposerBlock(machine, variant);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        MACHINE("fluid_transposer", null),
        BASIC("basic_fluid_transposing_factory", FactoryTier.BASIC),
        ADVANCED("advanced_fluid_transposing_factory", FactoryTier.ADVANCED),
        ELITE("elite_fluid_transposing_factory", FactoryTier.ELITE),
        ULTIMATE("ultimate_fluid_transposing_factory", FactoryTier.ULTIMATE);

        private final FactoryTier tier;
        private final BlockRegistryObject<TransposerBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<FluidTransposerTile> tile;

        Variant(String id, FactoryTier tier) {
            this.tier = tier;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, FluidTransposerTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
            if (tier == FactoryTier.ULTIMATE) {
                HigherFactories.extend(block, FluidTransposerTile::new, type -> new TransposerBlock(type, this));
            }
        }

        public TransposerBlock block() {
            return block.get();
        }

        public int lines() {
            return tier == null ? 1 : tier.processes;
        }
    }

    public static final class TransposerBlock extends FluidMachineBlock<FluidTransposerTile> {
        private final Variant variant;

        private TransposerBlock(Machine<FluidTransposerTile> machine, Variant variant) {
            super(machine);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
