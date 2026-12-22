package dev.mekenthalpy.transit;

import dev.mekenthalpy.Enthalpy;
import java.util.Arrays;
import mekanism.common.integration.energy.EnergyCompatUtils;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class Transit {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TILES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents DATA = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<CustomData>> STATE = DATA.registerComponentType(
          "transit_state", b -> b.persistent(CustomData.CODEC).networkSynchronized(CustomData.STREAM_CODEC));
    public static final DeferredItem<Item> LINK = ITEMS.register("plate_link", () -> new PlateLink());
    public static final DeferredBlock<TravelPipe> PIPE = pipe("viaduct", false);
    public static final DeferredBlock<TravelPipe> EXPRESS = pipe("express_viaduct", true);

    public enum Device {
        CHARGE("charge_plate"), LAUNCH("impulse_plate"), TRACTION("traction_plate"),
        SHIFT("shift_plate"), REDSTONE("signal_plate"), TELEPORT("teleport_plate"), STATION("viaduct_station"), RELAY("redstone_relay");
        public final String id;
        private final DeferredBlock<TransitBlock> block;

        Device(String id) {
            this.id = id;
            block = BLOCKS.register(id, () -> new TransitBlock(this));
            ITEMS.registerSimpleBlockItem(block);
        }

        public TransitBlock block() { return block.get(); }
    }

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransitTile>> TILE = TILES.register("transit",
          () -> BlockEntityType.Builder.of(TransitTile::new, Arrays.stream(Device.values()).map(Device::block)
                .toArray(TransitBlock[]::new)).build(null));

    private static DeferredBlock<TravelPipe> pipe(String id, boolean express) {
        var pipe = BLOCKS.register(id, () -> new TravelPipe(express));
        ITEMS.registerSimpleBlockItem(pipe);
        return pipe;
    }

    public static boolean hasRecordedTarget(net.minecraft.world.item.ItemStack link) {
        return link.has(STATE.get());
    }

    public static void register(IEventBus bus) {
        Device.values();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
        DATA.register(bus);
        StationMenu.register(bus);
        bus.addListener(Transit::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(mekanism.common.capabilities.Capabilities.STRICT_ENERGY.block(), TILE.get(), (t, side) -> t);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TILE.get(), (t, side) ->
              (IEnergyStorage) EnergyCompatUtils.wrapStrictEnergyHandler(Capabilities.EnergyStorage.BLOCK, t));
    }

    static Component text(String key, Object... args) {
        return Component.translatable("transit.mekenthalpy." + key, args);
    }

    private Transit() {}
}
