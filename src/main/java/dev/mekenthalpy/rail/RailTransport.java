package dev.mekenthalpy.rail;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.EquipmentIntegral;
import dev.mekenthalpy.rail.RailVariants.Finish;
import java.util.LinkedHashMap;
import java.util.Map;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RailTransport {
    public static final int ENERGY_CAPACITY = 500_000;
    public static final int FLUID_CAPACITY = 32_000;
    public static final int ENERGY_RATE = 4_000;
    public static final int FLUID_RATE = 1_000;
    public static final int AIR_CAPACITY = 4_800;
    static final int MAX_ENERGY_CARGO = ENERGY_CAPACITY * 16;
    static final int MAX_FLUID_CARGO = FLUID_CAPACITY * 16;

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TILES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<RailCargoMenu> CARGO_MENU = MENUS.register("rail_cargo", RailCargoMenu::fromNetwork);

    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> ENERGY =
            COMPONENTS.registerComponentType("rail_energy", type -> type.persistent(Codec.intRange(0, MAX_ENERGY_CARGO))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> AIR =
            COMPONENTS.registerComponentType("rail_air_supply", type -> type.persistent(Codec.intRange(0, AIR_CAPACITY))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HARDENED =
            COMPONENTS.registerComponentType("rail_hardened", type -> type.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<EquipmentIntegral>> INTEGRAL =
            COMPONENTS.registerComponentType("rail_integral", type -> type.persistent(EquipmentIntegral.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(EquipmentIntegral.CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> FLUID =
            COMPONENTS.registerComponentType("rail_fluid", type -> type.persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<EquipmentAugment>> AUGMENT =
            COMPONENTS.registerComponentType("rail_augment", type -> type.persistent(EquipmentAugment.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(EquipmentAugment.CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> CARGO =
            COMPONENTS.registerComponentType("rail_cargo", type -> type.persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));

    public static final DeferredBlock<RailDockBlock> DOCK = BLOCKS.register("rail_dock",
            () -> new RailDockBlock(BlockBehaviour.Properties.of().strength(3, 6).sound(SoundType.METAL).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> DOCK_ITEM = ITEMS.registerSimpleBlockItem(DOCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RailDockTile>> DOCK_TILE =
            TILES.register("rail_dock", () -> BlockEntityType.Builder.of(RailDockTile::new, DOCK.get()).build(null));

    private static final Map<String, DeferredBlock<Block>> TRACKS = new LinkedHashMap<>();

    static {
        track("", Finish.IRON, "crossover_rail");
        for (Finish material : new Finish[]{Finish.PRISMARINE, Finish.LUMINOUS}) {
            for (String kind : new String[]{"rail", "crossover_rail", "powered_rail", "detector_rail", "activator_rail"}) {
                track(material.getSerializedName() + "_", material, kind);
            }
        }
    }

    private static void track(String prefix, Finish finish, String kind) {
        var name = prefix + kind;
        var block = BLOCKS.<Block>register(name, () -> {
            var properties = BlockBehaviour.Properties.of().noCollission().strength(0.7F).sound(SoundType.METAL)
                    .lightLevel(state -> finish.light);
            return switch (kind) {
                case "powered_rail", "activator_rail" -> new RailVariants.Signal(properties, finish, kind.equals("powered_rail"));
                case "detector_rail" -> new RailVariants.Sensor(properties, finish);
                default -> new RailVariants.Travel(properties, finish, kind.equals("crossover_rail"));
            };
        });
        TRACKS.put(name, block);
        ITEMS.registerSimpleBlockItem(block);
    }

    public enum Cart {
        ENERGY("energy_minecart"), FLUID("fluid_minecart"), UNDERWATER("underwater_minecart");

        public final String id;
        private final DeferredHolder<EntityType<?>, EntityType<RailMinecart>> type;
        private final DeferredItem<RailCartItem> item;

        Cart(String id) {
            this.id = id;
            this.type = ENTITIES.register(id, () -> EntityType.Builder.<RailMinecart>of(
                            (entity, level) -> new RailMinecart(entity, level, this), MobCategory.MISC)
                    .sized(0.98F, 0.7F).clientTrackingRange(8).build(Enthalpy.MOD_ID + ":" + id));
            this.item = ITEMS.register(id, () -> new RailCartItem(this, new Item.Properties().stacksTo(1)));
        }

        public EntityType<RailMinecart> type() {
            return type.get();
        }

        public RailCartItem item() {
            return item.get();
        }
    }

    private RailTransport() {
    }

    public static Block track(String name) {
        return TRACKS.get(name).get();
    }

    public static void register(IEventBus bus) {
        Cart.values();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        TILES.register(bus);
        COMPONENTS.register(bus);
        MENUS.register(bus);
        NeoForge.EVENT_BUS.addListener(RailVariants::useConfigurator);
        bus.addListener(RailTransport::registerCapabilities);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(RailCartItem::registerDispensers));
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerEntity(Capabilities.EnergyStorage.ENTITY, Cart.ENERGY.type(), (cart, context) -> cart.energy());
        event.registerEntity(Capabilities.FluidHandler.ENTITY, Cart.FLUID.type(), (cart, context) -> cart.tank());
        event.registerItem(Capabilities.EnergyStorage.ITEM, (stack, context) -> RailCartItem.energy(stack), Cart.ENERGY.item());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> RailCartItem.tank(stack), Cart.FLUID.item());
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, DOCK_TILE.get(), (dock, side) -> dock.energy());
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, DOCK_TILE.get(), (dock, side) -> dock.tank());
    }
}
