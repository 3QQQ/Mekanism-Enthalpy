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

public final class RockMelterBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<RockMelterTile>> MENU =
            MENUS.register("rock_melter", RockMelterTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<RockMelterTile>> FACTORY_MENU =
            MENUS.register("rock_melting_factory", RockMelterTile.class,
                    (id, inventory, tile) -> FactoryGridLayout.FLUID_OUTPUT.createMenu(RockMelterBlocks.FACTORY_MENU, id, inventory, tile, tile.lineCount()));
    public static final BlockRegistryObject<MelterBlock, BlockItem> BLOCK = Variant.MACHINE.block;

    private RockMelterBlocks() {
    }

    private static MelterBlock createBlock(Variant variant) {
        Machine<RockMelterTile> machine = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy.rock_melter");
        machine.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.ENERGY),
                new AttributeGui(() -> variant.tier == null ? MENU : FACTORY_MENU, null),
                new AttributeSound(MekanismSounds.ENERGIZED_SMELTER),
                new AttributeEnergy(() -> 500L, () -> 240_000L * variant.lines()),
                AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY, Upgrade.MUFFLING));
        if (variant.tier != null) {
            machine.add(new AttributeTier<>(variant.tier));
        }
        if (variant != Variant.ULTIMATE) {
            machine.add(new AttributeUpgradeable(() -> Variant.values()[variant.ordinal() + 1].block));
        }
        return new MelterBlock(machine, variant);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        MACHINE("rock_melter", null),
        BASIC("basic_rock_melting_factory", FactoryTier.BASIC),
        ADVANCED("advanced_rock_melting_factory", FactoryTier.ADVANCED),
        ELITE("elite_rock_melting_factory", FactoryTier.ELITE),
        ULTIMATE("ultimate_rock_melting_factory", FactoryTier.ULTIMATE);

        private final FactoryTier tier;
        private final BlockRegistryObject<MelterBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<RockMelterTile> tile;

        Variant(String id, FactoryTier tier) {
            this.tier = tier;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, RockMelterTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
        }

        public MelterBlock block() {
            return block.get();
        }

        public int lines() {
            return tier == null ? 1 : tier.processes;
        }
    }

    public static final class MelterBlock extends FluidMachineBlock<RockMelterTile> {
        private final Variant variant;

        private MelterBlock(Machine<RockMelterTile> machine, Variant variant) {
            super(machine);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
