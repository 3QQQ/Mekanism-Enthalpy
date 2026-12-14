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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;

public final class WetSieveBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<WetSieveTile>> MENU =
            MENUS.register("wet_sieve", WetSieveTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<WetSieveTile>> FACTORY_MENU =
            MENUS.register("wet_sieving_factory", WetSieveTile.class, WetSieveBlocks::createFactoryMenu);
    public static final BlockRegistryObject<SieveBlock, BlockItem> BLOCK = Variant.MACHINE.block;

    private WetSieveBlocks() {
    }

    private static MekanismTileContainer<WetSieveTile> createFactoryMenu(int id, Inventory inventory, WetSieveTile tile) {
        return FactoryGridLayout.SAWING.createMenu(FACTORY_MENU, id, inventory, tile, tile.lineCount());
    }

    private static SieveBlock createBlock(Variant variant) {
        Machine<WetSieveTile> type = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy.wet_sieve");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY),
                new AttributeGui(() -> variant.tier == null ? MENU : FACTORY_MENU, null),
                new AttributeSound(MekanismSounds.NUTRITIONAL_LIQUIFIER),
                new AttributeEnergy(() -> 60L, () -> 32_000L * variant.lines()),
                AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING));
        if (variant.tier != null) {
            type.add(new AttributeTier<>(variant.tier));
        }
        if (variant != Variant.ULTIMATE) {
            type.add(new AttributeUpgradeable(() -> Variant.values()[variant.ordinal() + 1].block));
        }
        return new SieveBlock(type, variant);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        MACHINE("wet_sieve", null),
        BASIC("basic_wet_sieving_factory", FactoryTier.BASIC),
        ADVANCED("advanced_wet_sieving_factory", FactoryTier.ADVANCED),
        ELITE("elite_wet_sieving_factory", FactoryTier.ELITE),
        ULTIMATE("ultimate_wet_sieving_factory", FactoryTier.ULTIMATE);

        private final FactoryTier tier;
        private final BlockRegistryObject<SieveBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<WetSieveTile> tile;

        Variant(String id, FactoryTier tier) {
            this.tier = tier;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, WetSieveTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
            if (tier == FactoryTier.ULTIMATE) {
                HigherFactories.extend(block, WetSieveTile::new, type -> new SieveBlock(type, this));
            }
        }

        public SieveBlock block() {
            return block.get();
        }

        public int lines() {
            return tier == null ? 1 : tier.processes;
        }
    }

    public static final class SieveBlock extends FluidMachineBlock<WetSieveTile> {
        private final Variant variant;

        private SieveBlock(Machine<WetSieveTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
