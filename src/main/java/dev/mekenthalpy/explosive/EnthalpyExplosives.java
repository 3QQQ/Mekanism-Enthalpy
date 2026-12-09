package dev.mekenthalpy.explosive;

import dev.mekenthalpy.Enthalpy;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class EnthalpyExplosives {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);

    private static final Map<Payload, DeferredBlock<PayloadBlock>> CHARGES = new EnumMap<>(Payload.class);
    private static final Map<Payload, DeferredHolder<EntityType<?>, EntityType<PayloadTnt>>> PRIMED = new EnumMap<>(Payload.class);
    private static final Map<Payload, DeferredHolder<EntityType<?>, EntityType<PayloadCart>>> CARTS = new EnumMap<>(Payload.class);
    private static final Map<Payload, DeferredItem<PayloadCartItem>> CART_ITEMS = new EnumMap<>(Payload.class);
    private static final Map<Payload, DeferredHolder<EntityType<?>, EntityType<PayloadGrenade>>> PROJECTILES = new EnumMap<>(Payload.class);
    private static final Map<Payload, DeferredItem<GrenadeItem>> GRENADES = new EnumMap<>(Payload.class);

    public static final DeferredBlock<PulseNodeBlock> SIGNAL = BLOCKS.register("blast_signal",
            () -> new PulseNodeBlock(nodeProperties(), true));
    public static final DeferredBlock<PulseNodeBlock> RADIANCE = BLOCKS.register("blast_radiance",
            () -> new PulseNodeBlock(nodeProperties().lightLevel(state -> 14), false));
    public static final DeferredHolder<MobEffect, MobEffect> DISRUPTED =
            EFFECTS.register("disrupted", () -> new PayloadStatus(MobEffectCategory.HARMFUL, 0x664499, true));
    public static final DeferredHolder<MobEffect, MobEffect> BOUNCING =
            EFFECTS.register("bouncing", () -> new PayloadStatus(MobEffectCategory.NEUTRAL, 0x83A94A, false));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<RemoteTargets>> REMOTE_TARGETS =
            COMPONENTS.registerComponentType("detonator_targets",
                    builder -> builder.persistent(RemoteTargets.CODEC).networkSynchronized(RemoteTargets.STREAM_CODEC));
    public static final DeferredItem<DetonatorItem> DETONATOR =
            ITEMS.register("detonator", () -> new DetonatorItem(new Item.Properties().stacksTo(1)));

    static {
        for (Payload payload : Payload.values()) {
            if (payload.hasBlock()) {
                var blockId = payload.id + "_tnt";
                var cartId = blockId + "_minecart";
                var block = BLOCKS.register(blockId, () -> new PayloadBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.TNT), payload));
                CHARGES.put(payload, block);
                ITEMS.register(blockId, () -> new BlockItem(block.get(), new Item.Properties()));
                PRIMED.put(payload, ENTITIES.register("primed_" + blockId, () -> EntityType.Builder.<PayloadTnt>of(
                                (type, level) -> new PayloadTnt(type, level, payload), MobCategory.MISC)
                        .sized(.98F, .98F).clientTrackingRange(10).updateInterval(5).build(Enthalpy.MOD_ID + ":primed_" + blockId)));
                CARTS.put(payload, ENTITIES.register(cartId, () -> EntityType.Builder.<PayloadCart>of(
                                (type, level) -> new PayloadCart(type, level, payload), MobCategory.MISC)
                        .sized(.98F, .7F).clientTrackingRange(10).build(Enthalpy.MOD_ID + ":" + cartId)));
                CART_ITEMS.put(payload, ITEMS.register(cartId, () -> new PayloadCartItem(new Item.Properties().stacksTo(1), payload)));
            }
            var id = payload.id + "_grenade";
            PROJECTILES.put(payload, ENTITIES.register(id, () -> EntityType.Builder.<PayloadGrenade>of(
                            (type, level) -> new PayloadGrenade(type, level, payload), MobCategory.MISC)
                    .sized(.25F, .25F).clientTrackingRange(8).updateInterval(2).build(Enthalpy.MOD_ID + ":" + id)));
            GRENADES.put(payload, ITEMS.register(id, () -> new GrenadeItem(new Item.Properties().stacksTo(16), payload)));
        }
    }

    private EnthalpyExplosives() {
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EFFECTS.register(bus);
        COMPONENTS.register(bus);
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(PayloadCartItem::registerDispensers));
    }

    public static PayloadBlock block(Payload kind) {
        return CHARGES.get(kind).get();
    }

    public static EntityType<PayloadTnt> primed(Payload kind) {
        return PRIMED.get(kind).get();
    }

    public static EntityType<PayloadCart> cart(Payload kind) {
        return CARTS.get(kind).get();
    }

    public static PayloadCartItem cartItem(Payload kind) {
        return CART_ITEMS.get(kind).get();
    }

    public static EntityType<PayloadGrenade> projectile(Payload kind) {
        return PROJECTILES.get(kind).get();
    }

    public static GrenadeItem grenade(Payload kind) {
        return GRENADES.get(kind).get();
    }

    private static BlockBehaviour.Properties nodeProperties() {
        return BlockBehaviour.Properties.of().replaceable().noCollission().noOcclusion().instabreak().noLootTable();
    }
}
