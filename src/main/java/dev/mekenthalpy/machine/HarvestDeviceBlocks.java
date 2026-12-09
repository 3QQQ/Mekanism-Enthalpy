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
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class HarvestDeviceBlocks {
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    public static final DeferredItem<Item> AQUACHOW = ITEMS.registerSimpleItem("aquachow");
    public static final DeferredItem<Item> DEEP_AQUACHOW = ITEMS.registerSimpleItem("deep_aquachow");
    public static final DeferredItem<Item> JUNK_NET = ITEMS.registerSimpleItem("junk_net");

    public static final ContainerTypeRegistryObject<MekanismTileContainer<HiveHopperTile>> HIVE_MENU =
            MENUS.register("hive_hopper", HiveHopperTile.class);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<AquaticEntanglerTile>> FISHER_MENU =
            MENUS.register("aquatic_entangler", AquaticEntanglerTile.class);
    public static final BlockRegistryObject<FluidMachineBlock<HiveHopperTile>, BlockItem> HIVE =
            BLOCKS.register("hive_hopper", HarvestDeviceBlocks::hive);
    public static final BlockRegistryObject<FluidMachineBlock<AquaticEntanglerTile>, BlockItem> FISHER =
            BLOCKS.register("aquatic_entangler", HarvestDeviceBlocks::fisher);
    private static final TileEntityTypeRegistryObject<HiveHopperTile> HIVE_TILE =
            TILES.mekBuilder(HIVE, HiveHopperTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();
    private static final TileEntityTypeRegistryObject<AquaticEntanglerTile> FISHER_TILE =
            TILES.mekBuilder(FISHER, AquaticEntanglerTile::new).clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer).withSimple(Capabilities.CONFIG_CARD).build();

    private HarvestDeviceBlocks() {
    }

    private static FluidMachineBlock<HiveHopperTile> hive() {
        var type = new Machine<>(() -> HIVE_TILE, () -> "description.mekenthalpy.hive_hopper");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.FLUID), new AttributeGui(() -> HIVE_MENU, null));
        return new FluidMachineBlock<>(type);
    }

    private static FluidMachineBlock<AquaticEntanglerTile> fisher() {
        var type = new Machine<>(() -> FISHER_TILE, () -> "description.mekenthalpy.aquatic_entangler");
        type.add(AttributeSideConfig.create(TransmissionType.ITEM), new AttributeGui(() -> FISHER_MENU, null),
                AttributeUpgradeSupport.create(Upgrade.SPEED));
        return new FluidMachineBlock<>(type);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
        ITEMS.register(bus);
        FishingWork.register(bus);
    }
}
