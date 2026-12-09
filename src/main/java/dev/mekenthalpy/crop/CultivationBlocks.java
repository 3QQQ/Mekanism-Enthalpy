package dev.mekenthalpy.crop;

import dev.mekenthalpy.Enthalpy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.HayBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CultivationBlocks {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);

    public enum Crop {
        FLAX("flax", 0), ONION("onion", 0), RADISH("radish", 0), SADIROOT("sadiroot", 0), SPINACH("spinach", 0),
        BELL_PEPPER("bell_pepper", 4), EGGPLANT("eggplant", 4), GREEN_BEAN("green_bean", 4),
        PEANUT("peanut", 4), STRAWBERRY("strawberry", 4), TOMATO("tomato", 4), COFFEE("coffee", 6),
        TEA("tea", 4), HOPS("hops", 4);

        public final String id;
        final int regrowthAge;

        Crop(String id, int regrowthAge) {
            this.id = id;
            this.regrowthAge = regrowthAge;
        }
    }

    public enum Mushroom {
        GLOWSTONE("glowstone", 12), GUNPOWDER("gunpowder", 0), REDSTONE("redstone", 7), SLIME("slime", 0);

        public final String id;
        final int light;

        Mushroom(String id, int light) {
            this.id = id + "_mushroom";
            this.light = light;
        }
    }

    public static final String[] STORAGE_CROPS = {
            "amaranth", "barley", "corn", "flax", "onion", "radish", "rice", "sadiroot", "spinach",
            "bell_pepper", "eggplant", "green_bean", "hops", "peanut", "strawberry", "tomato", "coffee", "tea"
    };

    private static final Map<Crop, DeferredBlock<Block>> CROPS = new LinkedHashMap<>();
    private static final Map<Mushroom, DeferredBlock<ResourceMushroom>> MUSHROOMS = new LinkedHashMap<>();
    private static final Map<String, DeferredBlock<Block>> STORAGE = new LinkedHashMap<>();

    public static final DeferredBlock<Block> FROST_MELON = BLOCKS.register("frost_melon",
            () -> new FrostMelon(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_CYAN).strength(1)
                    .sound(SoundType.SNOW).randomTicks()));
    public static final DeferredBlock<StemBlock> FROST_MELON_STEM = BLOCKS.register("frost_melon_stem", () ->
            new StemBlock(FROST_MELON.getKey(), blockKey("attached_frost_melon_stem"), itemKey("frost_melon_seeds"), cropProperties()));
    public static final DeferredBlock<AttachedStemBlock> FROST_MELON_ATTACHED = BLOCKS.register("attached_frost_melon_stem", () ->
            new AttachedStemBlock(FROST_MELON_STEM.getKey(), FROST_MELON.getKey(), itemKey("frost_melon_seeds"), cropProperties()));
    public static final DeferredBlock<FertileSoil> FERTILE_SOIL = BLOCKS.register("phytosoil",
            () -> new FertileSoil(soilProperties()));
    public static final DeferredBlock<FarmBlock> TILLED_SOIL = BLOCKS.register("phytosoil_tilled",
            () -> new FertileSoil.Tilled(soilProperties()));
    public static final DeferredBlock<Block> CHEESE_WHEEL = feast("cheese_wheel", 4, 0.6F, "cheese_wedge");
    public static final DeferredBlock<Block> STUFFED_PUMPKIN = feast("stuffed_pumpkin", 3, 0.6F, "none");
    public static final DeferredBlock<Block> CARROT_CAKE = BLOCKS.register("carrot_cake",
            () -> new FeastBlock(feastProperties(), 2, 0.5F, id("none"), Optional.of(new MobEffectInstance(MobEffects.NIGHT_VISION, 1_800))));
    public static final DeferredBlock<Block> CHOCOLATE_CAKE = feast("chocolate_cake", 2, 0.55F, "none");
    public static final DeferredBlock<Block> SPICE_CAKE = BLOCKS.register("spice_cake",
            () -> new FeastBlock(feastProperties(), 2, 0.6F, id("none"), Optional.of(new MobEffectInstance(CultivationEffects.PANACEA, 100))));
    public static final DeferredBlock<Block> POTION_CAKE = BLOCKS.register("potion_cake",
            () -> new PotionFeastBlock(feastProperties()));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PotionFeastBlock.Filling>> POTION_FILLING =
            BLOCK_ENTITIES.register("potion_cake", () -> BlockEntityType.Builder
                    .of(PotionFeastBlock.Filling::new, POTION_CAKE.get()).build(null));

    static {
        for (Crop crop : Crop.values()) {
            CROPS.put(crop, BLOCKS.register(crop.id + "_crop", () -> crop == Crop.FLAX
                    ? new FlaxCrop(cropProperties())
                    : new FieldCrop(cropProperties(), id(crop.id + "_seeds"), id(crop.id), crop.regrowthAge, crop == Crop.SADIROOT)));
        }
        for (Mushroom mushroom : Mushroom.values()) {
            MUSHROOMS.put(mushroom, BLOCKS.register(mushroom.id + "_crop", () -> new ResourceMushroom(
                    cropProperties().sound(SoundType.NETHER_WART).lightLevel(state ->
                            state.getValue(ResourceMushroom.AGE) == 4 ? mushroom.light : 0),
                    id(mushroom.id + "_spores"))));
        }
        for (String crop : STORAGE_CROPS) {
            STORAGE.put(crop, BLOCKS.register(crop + "_block",
                    () -> new HayBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(0.6F).sound(SoundType.GRASS))));
        }
    }

    private CultivationBlocks() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        BLOCK_ENTITIES.register(bus);
    }

    public static DeferredBlock<Block> crop(Crop crop) {
        return CROPS.get(crop);
    }

    public static Block mushroom(Mushroom mushroom) {
        return MUSHROOMS.get(mushroom).get();
    }

    public static DeferredBlock<Block> storage(String crop) {
        return STORAGE.get(crop);
    }

    private static BlockBehaviour.Properties cropProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().noOcclusion()
                .randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties soilProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.8F)
                .sound(SoundType.GRAVEL).randomTicks().lightLevel(state -> state.getValue(FertileSoil.CHARGE) > 0 ? 5 : 0);
    }

    private static DeferredBlock<Block> feast(String name, int nutrition, float saturation, String serving) {
        return BLOCKS.register(name, () -> new FeastBlock(feastProperties(), nutrition, saturation, id(serving)));
    }

    private static BlockBehaviour.Properties feastProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F).sound(SoundType.WOOL)
                .noOcclusion().pushReaction(PushReaction.DESTROY);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path);
    }

    private static ResourceKey<Block> blockKey(String path) {
        return ResourceKey.create(Registries.BLOCK, id(path));
    }

    private static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(Registries.ITEM, id(path));
    }
}
