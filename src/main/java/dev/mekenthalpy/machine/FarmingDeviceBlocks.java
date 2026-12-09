package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.AttributeEnergy;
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

public final class FarmingDeviceBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<BatchComposterTile>> COMPOSTER_MENU =
            MENUS.register("batch_composter", BatchComposterTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<SoilInfuserTile>> SOIL_MENU =
            MENUS.register("phyto_soil_infuser", SoilInfuserTile.class);
    public static final BlockRegistryObject<FluidMachineBlock<BatchComposterTile>, BlockItem> COMPOSTER =
            BLOCKS.register("batch_composter", FarmingDeviceBlocks::composter);
    public static final BlockRegistryObject<FluidMachineBlock<SoilInfuserTile>, BlockItem> SOIL_INFUSER =
            BLOCKS.register("phyto_soil_infuser", FarmingDeviceBlocks::infuser);
    private static final TileEntityTypeRegistryObject<BatchComposterTile> COMPOSTER_TILE =
            TILES.mekBuilder(COMPOSTER, BatchComposterTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();
    private static final TileEntityTypeRegistryObject<SoilInfuserTile> SOIL_TILE =
            TILES.mekBuilder(SOIL_INFUSER, SoilInfuserTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();

    private FarmingDeviceBlocks() {
    }

    private static FluidMachineBlock<BatchComposterTile> composter() {
        var type = new Machine<>(() -> COMPOSTER_TILE, () -> "description.mekenthalpy.batch_composter");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM), new AttributeGui(() -> COMPOSTER_MENU, null),
                AttributeUpgradeSupport.create(Upgrade.SPEED));
        return new FluidMachineBlock<>(type);
    }

    private static FluidMachineBlock<SoilInfuserTile> infuser() {
        var type = new Machine<>(() -> SOIL_TILE, () -> "description.mekenthalpy.phyto_soil_infuser");
        type.add(AttributeSideConfig.create(TransmissionType.ENERGY, TransmissionType.ITEM),
                new AttributeGui(() -> SOIL_MENU, null), AttributeUpgradeSupport.create(Upgrade.SPEED, Upgrade.ENERGY),
                new AttributeEnergy(() -> SoilInfuserTile.GROWTH_COST, () -> 32_000L));
        return new FluidMachineBlock<>(type);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
        BatchComposterTile.register(bus);
    }
}
