package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeSideConfig;
import mekanism.common.block.attribute.AttributeUpgradeSupport;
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
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;

public final class EnvironmentalGeneratorBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<EnvironmentalGeneratorTile>> MENU =
            MENUS.register("environmental_generator", EnvironmentalGeneratorTile.class);

    private EnvironmentalGeneratorBlocks() {
    }

    public static void register(IEventBus bus) {
        Variant.values();
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        WATER("aqueous_accumulator", TransmissionType.FLUID),
        ROCK("igneous_extruder", TransmissionType.ITEM);

        private final String id;
        private final TransmissionType output;
        private final BlockRegistryObject<GeneratorBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<EnvironmentalGeneratorTile> tile;

        Variant(String id, TransmissionType output) {
            this.id = id;
            this.output = output;
            block = BLOCKS.register(id, this::createBlock);
            tile = TILES.mekBuilder(block, EnvironmentalGeneratorTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
        }

        private GeneratorBlock createBlock() {
            var type = new Machine<>(() -> tile, () -> "description.mekenthalpy." + id);
            type.add(AttributeSideConfig.create(output), new AttributeGui(() -> MENU, null));
            if (this == ROCK) {
                type.add(AttributeUpgradeSupport.create(Upgrade.SPEED));
            }
            return new GeneratorBlock(type, this);
        }

        public GeneratorBlock block() {
            return block.get();
        }

        public TransmissionType output() {
            return output;
        }
    }

    public static final class GeneratorBlock extends FluidMachineBlock<EnvironmentalGeneratorTile> {
        private final Variant variant;

        private GeneratorBlock(Machine<EnvironmentalGeneratorTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
