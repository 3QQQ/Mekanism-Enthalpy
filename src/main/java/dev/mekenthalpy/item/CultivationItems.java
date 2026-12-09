package dev.mekenthalpy.item;

import com.mojang.serialization.Codec;
import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.crop.CultivationBlocks;
import dev.mekenthalpy.crop.CultivationEffects;
import dev.mekenthalpy.crop.CultivationBlocks.Crop;
import dev.mekenthalpy.crop.CultivationBlocks.Mushroom;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CultivationItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> CAN_FLUID =
            COMPONENTS.registerComponentType("watering_can_fluid",
                    builder -> builder.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CAN_RANGE =
            COMPONENTS.registerComponentType("watering_can_range",
                    builder -> builder.persistent(Codec.intRange(0, 5)).networkSynchronized(ByteBufCodecs.VAR_INT));
    private static final Map<Crop, DeferredItem<ItemNameBlockItem>> SEEDS = new EnumMap<>(Crop.class);
    private static final Map<Mushroom, DeferredItem<ItemNameBlockItem>> SPORES = new EnumMap<>(Mushroom.class);

    public static final DeferredItem<Item> FLOUR = ITEMS.registerSimpleItem("flour");
    public static final DeferredItem<Item> DOUGH = food("dough", 1, 0.2F, null);
    public static final DeferredItem<Item> JAR = ITEMS.registerSimpleItem("jar");
    public static final DeferredItem<Item> PEANUT_BUTTER = food("peanut_butter", 4, 0.6F, JAR);
    public static final DeferredItem<Item> JELLY = food("jelly", 4, 0.5F, JAR);
    public static final DeferredItem<Item> TOMATO_SAUCE = food("tomato_sauce", 3, 0.5F, JAR);
    public static final DeferredItem<Item> COOKED_MUSHROOM = food("cooked_mushroom", 4, 0.5F, null);
    public static final DeferredItem<Item> COOKED_EGGPLANT = food("cooked_eggplant", 5, 0.6F, null);
    public static final DeferredItem<Item> CHEESE_WEDGE = food("cheese_wedge", 4, 0.6F, null);
    public static final DeferredItem<Item> FORTUNE_COOKIE = ITEMS.register("fortune_cookie",
            () -> new FortuneCookieItem(foodProperties(2, 0.3F, null)));
    public static final DeferredItem<Item> GREEN_BEAN_PIE = food("green_bean_pie", 7, 0.6F, null);
    public static final DeferredItem<Item> PBJ_SANDWICH = food("pbj_sandwich", 7, 0.75F, null);
    public static final DeferredItem<Item> STUFFED_PEPPER = food("stuffed_pepper", 7, 0.65F, null);
    public static final DeferredItem<Item> SUSHI_MAKI = food("sushi_maki", 3, 0.6F, null);
    public static final DeferredItem<Item> SPRING_SALAD = food("spring_salad", 6, 0.7F, Items.BOWL, MobEffects.JUMP, 3_600);
    public static final DeferredItem<Item> HEARTY_STEW = food("hearty_stew", 9, 0.8F, Items.BOWL, MobEffects.HEALTH_BOOST, 3_600);
    public static final DeferredItem<Item> XP_STEW = ITEMS.register("xp_stew", () ->
            new ExperienceStewItem(foodProperties(new FoodProperties.Builder().nutrition(6).saturationModifier(0.7F)
                    .alwaysEdible().effect(() -> new MobEffectInstance(CultivationEffects.CLARITY, 3_600), 1F), Items.BOWL)));
    public static final DeferredItem<Item> FROST_MELON_SLICE = food("frost_melon_slice", 3, 0.45F, null, MobEffects.FIRE_RESISTANCE, 200);
    public static final DeferredItem<ItemNameBlockItem> FROST_MELON_SEEDS = ITEMS.register("frost_melon_seeds",
            () -> new ItemNameBlockItem(CultivationBlocks.FROST_MELON_STEM.get(), new Item.Properties()));
    public static final DeferredItem<BlockItem> FROST_MELON = ITEMS.registerSimpleBlockItem(CultivationBlocks.FROST_MELON);
    public static final DeferredItem<BlockItem> FERTILE_SOIL = ITEMS.registerSimpleBlockItem(CultivationBlocks.FERTILE_SOIL);
    public static final DeferredItem<WateringCanItem> WATERING_CAN =
            ITEMS.register("watering_can", WateringCanItem::new);

    static {
        for (Crop crop : Crop.values()) {
            switch (crop) {
                case FLAX, SADIROOT, TEA, HOPS -> ITEMS.registerSimpleItem(crop.id);
                case PEANUT, STRAWBERRY, COFFEE -> food(crop.id, 2, 0.35F, null);
                default -> food(crop.id, 2, 0.4F, null);
            }
            SEEDS.put(crop, ITEMS.register(crop.id + "_seeds",
                    () -> new ItemNameBlockItem(CultivationBlocks.crop(crop).get(), new Item.Properties())));
        }
        for (Mushroom mushroom : Mushroom.values()) {
            SPORES.put(mushroom, ITEMS.register(mushroom.id + "_spores",
                    () -> new ItemNameBlockItem(CultivationBlocks.mushroom(mushroom), new Item.Properties())));
        }
        for (String crop : CultivationBlocks.STORAGE_CROPS) {
            ITEMS.registerSimpleBlockItem(CultivationBlocks.storage(crop));
        }
        ITEMS.registerSimpleBlockItem(CultivationBlocks.CHEESE_WHEEL);
        ITEMS.registerSimpleBlockItem(CultivationBlocks.STUFFED_PUMPKIN);
        ITEMS.registerSimpleBlockItem(CultivationBlocks.CARROT_CAKE);
        ITEMS.registerSimpleBlockItem(CultivationBlocks.CHOCOLATE_CAKE);
        ITEMS.registerSimpleBlockItem(CultivationBlocks.SPICE_CAKE);
        ITEMS.registerSimpleBlockItem(CultivationBlocks.POTION_CAKE);
    }

    private CultivationItems() {
    }

    public static DeferredItem<ItemNameBlockItem> seeds(Crop crop) {
        return SEEDS.get(crop);
    }

    public static DeferredItem<ItemNameBlockItem> spores(Mushroom mushroom) {
        return SPORES.get(mushroom);
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(CultivationItems::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> WateringCanItem.contents(stack), WATERING_CAN.get());
    }

    static DeferredItem<Item> food(String name, int nutrition, float saturation, ItemLike container) {
        return ITEMS.register(name, () -> new Item(foodProperties(nutrition, saturation, container)));
    }

    private static DeferredItem<Item> food(String name, int nutrition, float saturation, ItemLike container, Holder<MobEffect> effect,
            int ticks) {
        return ITEMS.register(name, () -> new Item(foodProperties(new FoodProperties.Builder().nutrition(nutrition)
                .saturationModifier(saturation).alwaysEdible().effect(() -> new MobEffectInstance(effect, ticks), 1F), container)));
    }

    private static Item.Properties foodProperties(int nutrition, float saturation, ItemLike container) {
        return foodProperties(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation), container);
    }

    private static Item.Properties foodProperties(FoodProperties.Builder food, ItemLike container) {
        var properties = new Item.Properties();
        if (container != null) {
            food.usingConvertsTo(container);
            properties.stacksTo(16).craftRemainder(container.asItem());
        }
        return properties.food(food.build());
    }
}
