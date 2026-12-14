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

public final class FractionatorBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<FractionatorTile>> MENU =
            MENUS.register("fractionator", FractionatorTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<FractionatorTile>> FACTORY_MENU =
            MENUS.register("fractionating_factory", FractionatorTile.class,
                    (id, inventory, tile) -> FactoryGridLayout.FLUID_ONLY.createMenu(FractionatorBlocks.FACTORY_MENU, id, inventory, tile, tile.lineCount()));
    public static final long ENERGY_PER_LINE = 32_000;

    private FractionatorBlocks() {
    }

    public static void register(IEventBus bus) {
        Variant.values();
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    private static FractionatorBlock createBlock(Variant variant) {
        Machine<FractionatorTile> type = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy.fractionator");
        type.add(AttributeSideConfig.create(TransmissionType.FLUID, TransmissionType.ITEM, TransmissionType.ENERGY),
                new AttributeGui(() -> variant.tier == null ? MENU : FACTORY_MENU, null),
                new AttributeSound(MekanismSounds.ROTARY_CONDENSENTRATOR),
                new AttributeEnergy(() -> 40L, () -> ENERGY_PER_LINE * variant.lines()),
                AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING));
        if (variant.tier != null) {
            type.add(new AttributeTier<>(variant.tier));
        }
        if (variant != Variant.ULTIMATE) {
            type.add(new AttributeUpgradeable(() -> Variant.values()[variant.ordinal() + 1].block));
        }
        return new FractionatorBlock(type, variant);
    }

    public enum Variant {
        MACHINE("fractionator", null),
        BASIC("basic_fractionating_factory", FactoryTier.BASIC),
        ADVANCED("advanced_fractionating_factory", FactoryTier.ADVANCED),
        ELITE("elite_fractionating_factory", FactoryTier.ELITE),
        ULTIMATE("ultimate_fractionating_factory", FactoryTier.ULTIMATE);

        private final FactoryTier tier;
        private final BlockRegistryObject<FractionatorBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<FractionatorTile> tile;

        Variant(String name, FactoryTier tier) {
            this.tier = tier;
            this.block = BLOCKS.register(name, () -> createBlock(this));
            this.tile = TILES.mekBuilder(block, FractionatorTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
            if (tier == FactoryTier.ULTIMATE) {
                HigherFactories.extend(block, FractionatorTile::new, type -> new FractionatorBlock(type, this));
            }
        }

        public FractionatorBlock block() {
            return block.get();
        }

        public int lines() {
            return tier == null ? 1 : tier.processes;
        }
    }

    public static final class FractionatorBlock extends FluidMachineBlock<FractionatorTile> {
        private final Variant variant;

        private FractionatorBlock(Machine<FractionatorTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }

    }
}
