package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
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

public final class ThermalMediatorBlock extends FluidMachineBlock<ThermalMediatorTile> {
    private static final String ID = "thermal_mediator";
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<ThermalMediatorTile>> MENU =
            MENUS.register(ID, ThermalMediatorTile.class);
    public static final BlockRegistryObject<ThermalMediatorBlock, BlockItem> BLOCK = BLOCKS.register(ID, ThermalMediatorBlock::new);
    private static final TileEntityTypeRegistryObject<ThermalMediatorTile> TILE = TILES.mekBuilder(BLOCK, ThermalMediatorTile::new)
            .clientTicker(TileEntityMekanism::tickClient)
            .serverTicker(TileEntityMekanism::tickServer)
            .withSimple(Capabilities.CONFIG_CARD)
            .build();

    private ThermalMediatorBlock() {
        super(mediatorType());
    }

    private static Machine<ThermalMediatorTile> mediatorType() {
        var type = new Machine<ThermalMediatorTile>(() -> TILE, () -> "description.mekenthalpy." + ID);
        type.add(AttributeSideConfig.create(TransmissionType.FLUID, TransmissionType.HEAT), new AttributeGui(() -> MENU, null));
        return type;
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }
}
