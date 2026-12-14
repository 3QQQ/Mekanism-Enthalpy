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

public final class ColdFormerBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<ColdFormerTile>> MENU =
            MENUS.register("cold_former", ColdFormerTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<ColdFormerTile>> FACTORY_MENU =
            MENUS.register("cold_forming_factory", ColdFormerTile.class, ColdFormerBlocks::createFactoryMenu);
    public static final BlockRegistryObject<FormerBlock, BlockItem> BLOCK = Variant.MACHINE.block;

    private ColdFormerBlocks() {
    }

    private static MekanismTileContainer<ColdFormerTile> createFactoryMenu(int id, Inventory inventory, ColdFormerTile tile) {
        return FactoryGridLayout.COLD_FORMING.createMenu(FACTORY_MENU, id, inventory, tile, tile.lineCount());
    }

    private static FormerBlock createBlock(Variant variant) {
        Machine<ColdFormerTile> type = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy.cold_former");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY),
                new AttributeGui(() -> variant.tier == null ? MENU : FACTORY_MENU, null),
                new AttributeSound(MekanismSounds.ROTARY_CONDENSENTRATOR),
                new AttributeEnergy(() -> 60L, () -> 32_000L * variant.lines()),
                AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING));
        if (variant.tier != null) {
            type.add(new AttributeTier<>(variant.tier));
        }
        if (variant != Variant.ULTIMATE) {
            type.add(new AttributeUpgradeable(() -> Variant.values()[variant.ordinal() + 1].block));
        }
        return new FormerBlock(type, variant);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        MACHINE("cold_former", null),
        BASIC("basic_cold_forming_factory", FactoryTier.BASIC),
        ADVANCED("advanced_cold_forming_factory", FactoryTier.ADVANCED),
        ELITE("elite_cold_forming_factory", FactoryTier.ELITE),
        ULTIMATE("ultimate_cold_forming_factory", FactoryTier.ULTIMATE);

        private final FactoryTier tier;
        private final BlockRegistryObject<FormerBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<ColdFormerTile> tile;

        Variant(String id, FactoryTier tier) {
            this.tier = tier;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, ColdFormerTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
            if (tier == FactoryTier.ULTIMATE) {
                HigherFactories.extend(block, ColdFormerTile::new, type -> new FormerBlock(type, this));
            }
        }

        public FormerBlock block() {
            return block.get();
        }

        public int lines() {
            return tier == null ? 1 : tier.processes;
        }
    }

    public static final class FormerBlock extends FluidMachineBlock<ColdFormerTile> {
        private final Variant variant;

        private FormerBlock(Machine<ColdFormerTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
