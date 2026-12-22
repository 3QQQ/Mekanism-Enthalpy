package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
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

public final class AutomationBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<AutomationTile>> MENU =
            MENUS.register("automated_device", AutomationTile.class);

    private AutomationBlocks() {
    }

    public static void register(IEventBus bus) {
        Variant.values();
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        ACTIVATOR("autonomous_activator", false),
        BREAKER("terrain_breaker", false),
        CAPTURE("creature_encapsulator", false),
        ARCANE("arcane_ensorcellator", true),
        FABRICATOR("fluid_fabricator", true);

        public final String id;
        public final boolean tank;
        private final BlockRegistryObject<DeviceBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<AutomationTile> tile;

        Variant(String id, boolean tank) {
            this.id = id;
            this.tank = tank;
            block = BLOCKS.register(id, this::createBlock);
            tile = TILES.mekBuilder(block, AutomationTile::new).clientTicker(TileEntityMekanism::tickClient)
                  .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();
        }

        private DeviceBlock createBlock() {
            var type = new Machine<AutomationTile>(() -> tile, () -> "description.mekenthalpy." + id);
            type.add(tank ? AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID)
                  : AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY),
                  new AttributeGui(() -> MENU, null), new AttributeEnergy(() -> 400L, () -> tank ? 2560000L : 128000L),
                  mekanism.common.block.attribute.AttributeUpgradeSupport.create(mekanism.api.Upgrade.SPEED, mekanism.api.Upgrade.ENERGY));
            return new DeviceBlock(type, this);
        }

        public DeviceBlock block() { return block.get(); }
    }

    public static final class DeviceBlock extends FluidMachineBlock<AutomationTile> {
        final Variant variant;
        private DeviceBlock(Machine<AutomationTile> type, Variant variant) {
            super(type);
            this.variant = variant;
        }
    }
}
