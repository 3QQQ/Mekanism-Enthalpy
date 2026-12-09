package dev.mekenthalpy.elemental;

import dev.mekenthalpy.Enthalpy;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EnthalpyElementals {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Enthalpy.MOD_ID);

    private static final Map<ElementKind, DeferredHolder<EntityType<?>, EntityType<ElementalMob>>> MOBS = new EnumMap<>(ElementKind.class);
    private static final Map<ElementKind, DeferredHolder<EntityType<?>, EntityType<ElementalBolt>>> BOLTS = new EnumMap<>(ElementKind.class);
    private static final Map<ElementKind, DeferredItem<Item>> POWDERS = new EnumMap<>(ElementKind.class);
    private static final Map<ElementKind, DeferredItem<ElementalChargeItem>> CHARGES = new EnumMap<>(ElementKind.class);

    public static final DeferredBlock<Block> COOLED_LAVA = BLOCKS.register("cooled_lava", () -> new CooledLavaBlock(
            BlockBehaviour.Properties.ofFullCopy(Blocks.MAGMA_BLOCK).strength(-1, 3_600_000).pushReaction(PushReaction.BLOCK)
                    .noLootTable().lightLevel(state -> 2)));

    public static final DeferredHolder<MobEffect, MobEffect> SUNDERED = EFFECTS.register("sundered",
            () -> new ElementalDebuff(0x8B6853).addAttributeModifier(Attributes.ARMOR, id("sundered_armor"), -.25,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    public static final DeferredHolder<MobEffect, MobEffect> SHOCKED = EFFECTS.register("shocked",
            () -> new ElementalDebuff(0xE4C658).addAttributeModifier(Attributes.ATTACK_DAMAGE, id("shocked_attack"), -6,
                    AttributeModifier.Operation.ADD_VALUE));
    public static final DeferredHolder<MobEffect, MobEffect> CHILLED = EFFECTS.register("chilled",
            () -> new ElementalDebuff(0x8CD6F0)
                    .addAttributeModifier(Attributes.MOVEMENT_SPEED, id("chilled_move"), -.30, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)
                    .addAttributeModifier(Attributes.ATTACK_SPEED, id("chilled_attack_speed"), -.4, AttributeModifier.Operation.ADD_VALUE));

    static {
        for (var kind : ElementKind.values()) {
            var mob = ENTITIES.register(kind.id, () -> EntityType.Builder.<ElementalMob>of(
                            (type, world) -> new ElementalMob(type, world, kind), MobCategory.MONSTER)
                    .sized(.72F, 1.65F).clientTrackingRange(8).build(Enthalpy.MOD_ID + ":" + kind.id));
            MOBS.put(kind, mob);
            var boltId = kind.id + "_projectile";
            BOLTS.put(kind, ENTITIES.register(boltId, () -> EntityType.Builder.<ElementalBolt>of(
                            (type, world) -> new ElementalBolt(type, world, kind), MobCategory.MISC)
                    .sized(.25F, .25F).clientTrackingRange(8).updateInterval(2).build(Enthalpy.MOD_ID + ":" + boltId)));
            ITEMS.register(kind.id + "_spawn_egg", () ->
                    new DeferredSpawnEggItem(mob, kind.primaryColor, kind.highlightColor, new Item.Properties()));
            ITEMS.registerSimpleItem(kind.id + "_rod");
            POWDERS.put(kind, ITEMS.registerSimpleItem(kind.id + "_powder"));
            var chargeId = switch (kind) {
                case BASALZ -> "earth_charge";
                case BLIZZ -> "ice_charge";
                case BLITZ -> "lightning_charge";
            };
            CHARGES.put(kind, ITEMS.register(chargeId, () -> new ElementalChargeItem(kind)));
        }
    }

    private EnthalpyElementals() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        ITEMS.register(bus);
        EFFECTS.register(bus);
        bus.addListener(EnthalpyElementals::registerAttributes);
        bus.addListener(EnthalpyElementals::registerSpawns);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(ElementalChargeItem::registerDispensers));
    }

    private static void registerAttributes(EntityAttributeCreationEvent event) {
        for (var kind : ElementKind.values()) {
            event.put(mob(kind), Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH, 20)
                    .add(Attributes.MOVEMENT_SPEED, kind.speed)
                    .add(Attributes.FLYING_SPEED, kind == ElementKind.BLIZZ ? .34 : 0)
                    .add(Attributes.ATTACK_DAMAGE, kind.meleeDamage)
                    .add(Attributes.FOLLOW_RANGE, 36)
                    .build());
        }
    }

    private static void registerSpawns(RegisterSpawnPlacementsEvent event) {
        for (var kind : ElementKind.values()) {
            event.register(mob(kind), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    Monster::checkMonsterSpawnRules, RegisterSpawnPlacementsEvent.Operation.REPLACE);
        }
    }

    public static EntityType<ElementalMob> mob(ElementKind kind) {
        return MOBS.get(kind).get();
    }

    public static EntityType<ElementalBolt> bolt(ElementKind kind) {
        return BOLTS.get(kind).get();
    }

    public static ElementalChargeItem charge(ElementKind kind) {
        return CHARGES.get(kind).get();
    }

    static Item powder(ElementKind kind) {
        return POWDERS.get(kind).get();
    }

    public static Holder<MobEffect> effect(ElementKind kind) {
        return switch (kind) {
            case BASALZ -> SUNDERED;
            case BLITZ -> SHOCKED;
            case BLIZZ -> CHILLED;
        };
    }

    static ResourceKey<DamageType> projectileDamage(ElementKind kind) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, id(kind.id + "_projectile"));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path);
    }

    private static final class ElementalDebuff extends MobEffect {
        private ElementalDebuff(int color) {
            super(MobEffectCategory.HARMFUL, color);
        }
    }
}
