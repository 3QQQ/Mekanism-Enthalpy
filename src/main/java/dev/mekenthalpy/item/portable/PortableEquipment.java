package dev.mekenthalpy.item.portable;

import dev.mekenthalpy.item.EquipmentAugment;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import mekanism.api.security.IItemSecurityUtils;
import mekanism.common.capabilities.security.SecurityObject;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class PortableEquipment {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);

    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> FLORB_FLUID =
            COMPONENTS.registerComponentType("florb_fluid", type -> type.persistent(SimpleFluidContent.CODEC)
                    .networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> SATCHEL_HARDENED =
            COMPONENTS.registerComponentType("satchel_hardened", type -> type.persistent(Codec.BOOL)
                    .networkSynchronized(ByteBufCodecs.BOOL));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SatchelItem.Integral>> SATCHEL_INTEGRAL =
            COMPONENTS.registerComponentType("satchel_integral", type -> type.persistent(SatchelItem.Integral.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(SatchelItem.Integral.CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> SATCHEL_MODE =
            COMPONENTS.registerComponentType("satchel_mode", type -> type.persistent(Codec.intRange(0, 7))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> SATCHEL_FILTER =
            COMPONENTS.registerComponentType("satchel_filter", type -> type.persistent(ItemContainerContents.CODEC)
                    .networkSynchronized(ItemContainerContents.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<EquipmentAugment>> SATCHEL_AUGMENT =
            COMPONENTS.registerComponentType("satchel_augment", type -> type.persistent(EquipmentAugment.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(EquipmentAugment.CODEC)));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CRYSTAL_EXPERIENCE =
            COMPONENTS.registerComponentType("crystal_experience", type -> type.persistent(Codec.intRange(0, ExperienceCrystalItem.MAX_STORED))
                    .networkSynchronized(ByteBufCodecs.VAR_INT));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> CRYSTAL_COLLECTING =
            COMPONENTS.registerComponentType("crystal_collecting", type -> type.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredItem<FlorbItem> FLORB = ITEMS.register("florb", FlorbItem::new);
    public static final DeferredItem<RedprintItem> REDPRINT = ITEMS.register("redprint", RedprintItem::new);
    public static final DeferredItem<SatchelItem> SATCHEL = ITEMS.register("satchel", SatchelItem::new);
    public static final DeferredItem<ExperienceCrystalItem> EXPERIENCE_CRYSTAL = ITEMS.register("experience_crystal", ExperienceCrystalItem::new);
    public static final DeferredItem<SignalumLockItem> SIGNALUM_LOCK = ITEMS.register("signalum_security_lock", SignalumLockItem::new);
    public static final DeferredHolder<MenuType<?>, MenuType<SatchelMenu>> SATCHEL_MENU = MENUS.register("satchel",
            () -> IMenuTypeExtension.create(SatchelMenu::fromNetwork));
    public static final DeferredItem<Item> SYRUP_BOTTLE = ITEMS.register("syrup_bottle", () ->
            new Item(new Item.Properties().stacksTo(16).food(new FoodProperties.Builder()
                    .nutrition(3).saturationModifier(0.5F).usingConvertsTo(Items.GLASS_BOTTLE).build())) {
                @Override
                public UseAnim getUseAnimation(ItemStack stack) {
                    return UseAnim.DRINK;
                }
            });
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownFlorb>> THROWN_FLORB =
            ENTITIES.register("thrown_florb", () -> EntityType.Builder.of(ThrownFlorb::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(8).updateInterval(2)
                    .build(Enthalpy.MOD_ID + ":thrown_florb"));

    private PortableEquipment() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        ENTITIES.register(bus);
        MENUS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(PortableEquipment::registerCapabilities);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, SatchelItem::collectPickup);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, RedprintItem::onPlacement);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> FlorbItem.tank(stack), FLORB.get());
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new ExperienceCrystalItem.Tank(stack), EXPERIENCE_CRYSTAL.get());
        var security = IItemSecurityUtils.INSTANCE;
        event.registerItem(security.ownerCapability(), (stack, context) -> new SecurityObject(stack), SATCHEL.get());
        event.registerItem(security.securityCapability(), (stack, context) -> new SecurityObject(stack), SATCHEL.get());
    }
}
