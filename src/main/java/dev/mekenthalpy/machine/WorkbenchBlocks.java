package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.menu.WorkbenchMenu;
import mekanism.common.block.attribute.AttributeEnergy;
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

public final class WorkbenchBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<WorkbenchTile>> MENU =
            MENUS.register("portable_workbench", WorkbenchTile.class, WorkbenchMenu::new);

    private WorkbenchBlocks() {
    }

    public static void register(IEventBus bus) {
        Variant.values();
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
        WorkbenchTile.register(bus);
    }

    public enum Variant {
        CHARGER("charge_bench", 128_000, TransmissionType.ITEM),
        TINKER("tinker_bench", 32_000, TransmissionType.FLUID);

        private final String id;
        private final long capacity;
        private final TransmissionType secondary;
        private final BlockRegistryObject<BenchBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<WorkbenchTile> tile;

        Variant(String id, long capacity, TransmissionType secondary) {
            this.id = id;
            this.capacity = capacity;
            this.secondary = secondary;
            block = BLOCKS.register(id, this::createBlock);
            var builder = TILES.mekBuilder(block, WorkbenchTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD);
            if (secondary == TransmissionType.FLUID) {
                builder.without(Capabilities.ITEM.block());
            }
            tile = builder.build();
        }

        private BenchBlock createBlock() {
            var type = new Machine<>(() -> tile, () -> "description.mekenthalpy." + id);
            type.add(this == CHARGER ? AttributeSideConfig.create(TransmissionType.ENERGY, TransmissionType.ITEM, TransmissionType.FLUID)
                  : AttributeSideConfig.create(TransmissionType.ENERGY, secondary), new AttributeGui(() -> MENU, null),
                    new AttributeEnergy(() -> this == CHARGER ? 400L : 200L, () -> capacity));
            return new BenchBlock(type, this);
        }

        public BenchBlock block() {
            return block.get();
        }
    }

    public static final class BenchBlock extends FluidMachineBlock<WorkbenchTile> {
        final Variant variant;

        private BenchBlock(Machine<WorkbenchTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }
    }
}
