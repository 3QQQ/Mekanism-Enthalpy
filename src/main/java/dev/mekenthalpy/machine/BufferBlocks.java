package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.BufferMenu;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeSideConfig;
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

public final class BufferBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<BufferTile>> MENU =
            MENUS.register("industrial_buffer", BufferTile.class, BufferMenu::new);

    private BufferBlocks() {
    }

    private static BufferBlock createBlock(Variant variant) {
        var type = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy." + variant.id);
        type.add(AttributeSideConfig.create(variant.transmission), new AttributeGui(() -> MENU, null));
        return new BufferBlock(type, variant);
    }

    public static void register(IEventBus bus) {
        Variant.values();
        BufferStockRules.register(bus);
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        ITEMS("material_buffer", TransmissionType.ITEM),
        FLUIDS("dual_reservoir", TransmissionType.FLUID);

        private final String id;
        private final TransmissionType transmission;
        private final BlockRegistryObject<BufferBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<BufferTile> tile;

        Variant(String id, TransmissionType transmission) {
            this.id = id;
            this.transmission = transmission;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, BufferTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
        }

        public BufferBlock block() {
            return block.get();
        }

        public TransmissionType transmission() {
            return transmission;
        }
    }

    public static final class BufferBlock extends FluidMachineBlock<BufferTile> {
        private final Variant variant;

        private BufferBlock(Machine<BufferTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }

        public Variant variant() {
            return variant;
        }
    }
}
