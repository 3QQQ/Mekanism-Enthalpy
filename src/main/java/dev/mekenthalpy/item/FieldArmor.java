package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class FieldArmor {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Enthalpy.MOD_ID);
    private static final List<ArmorItem.Type> TYPES = List.of(ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
            ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS);
    private static final TagKey<DamageType> STINGS = TagKey.create(Registries.DAMAGE_TYPE, id("sting_hazards"));
    private static final TagKey<DamageType> ENVIRONMENT = TagKey.create(Registries.DAMAGE_TYPE, id("field_hazards"));
    private static final TagKey<MobEffect> EFFECTS = TagKey.create(Registries.MOB_EFFECT, id("field_hazards"));

    private FieldArmor() {
    }

    public static void register(IEventBus bus) {
        for (Suit suit : Suit.values()) {
            var fabric = ITEMS.registerSimpleItem(suit.id + "_fabric");
            var material = MATERIALS.register(suit.id, () -> material(fabric, suit.id));
            for (var type : TYPES) {
                ITEMS.register(suit.id + "_" + type.getName(), () -> new Piece(suit, material, type));
            }
        }
        MATERIALS.register(bus);
        ITEMS.register(bus);
    }

    private static ArmorMaterial material(Supplier<? extends Item> fabric, String suitId) {
        return new ArmorMaterial(Map.of(ArmorItem.Type.HELMET, 1, ArmorItem.Type.CHESTPLATE, 2,
                ArmorItem.Type.LEGGINGS, 1, ArmorItem.Type.BOOTS, 1), 10, SoundEvents.ARMOR_EQUIP_LEATHER,
                () -> Ingredient.of(fabric.get()), List.of(new ArmorMaterial.Layer(id(suitId))),
                0, 0);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void mitigateHazard(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide || event.getNewDamage() <= 0) {
            return;
        }
        DamageSource source = event.getSource();
        boolean sting = source.is(STINGS);
        boolean hazard = source.is(ENVIRONMENT);
        if (!sting && !hazard) {
            return;
        }
        var pieces = wornPieces(player, sting, hazard);
        if (!pieces.isEmpty()) {
            event.setNewDamage(event.getNewDamage() * (1F - (float) pieces.size() / TYPES.size()));
            wear(player, pieces);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void resistHazardousEffect(MobEffectEvent.Applicable event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide
                || event.getResult() == MobEffectEvent.Applicable.Result.DO_NOT_APPLY) {
            return;
        }
        var effect = event.getEffectInstance().getEffect();
        if (effect.is(MobEffects.POISON) && event.getEffectSource() instanceof Bee
                && wornPieces(player, true, false).size() == TYPES.size()) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            return;
        }
        if (!effect.is(EFFECTS)) {
            return;
        }
        var pieces = wornPieces(player, false, true);
        if (!pieces.isEmpty() && player.getRandom().nextInt(TYPES.size()) < pieces.size()) {
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            wear(player, pieces);
        }
    }

    private static List<ItemStack> wornPieces(Player player, boolean beekeeper, boolean hazmat) {
        var pieces = new ArrayList<ItemStack>(TYPES.size());
        for (var type : TYPES) {
            var stack = player.getItemBySlot(type.getSlot());
            if (stack.getItem() instanceof Piece piece && piece.getType() == type
                    && (beekeeper && piece.suit == Suit.BEEKEEPER || hazmat && piece.suit == Suit.HAZMAT)) {
                pieces.add(stack);
            }
        }
        return pieces;
    }

    private static void wear(Player player, List<ItemStack> pieces) {
        var stack = pieces.get(player.getRandom().nextInt(pieces.size()));
        stack.hurtAndBreak(1, player, ((Piece) stack.getItem()).getEquipmentSlot());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, path);
    }

    private enum Suit {
        BEEKEEPER("beekeeper", 11),
        DIVING("diving", 13),
        HAZMAT("hazmat", 15);

        private final String id;
        private final int durability;

        Suit(String id, int durability) {
            this.id = id;
            this.durability = durability;
        }
    }

    private static final class Piece extends ArmorItem {
        private final Suit suit;

        private Piece(Suit suit, Holder<ArmorMaterial> material, Type type) {
            super(material, type, new Properties().durability(type.getDurability(suit.durability)));
            this.suit = suit;
        }

        @Override
        public ItemAttributeModifiers getDefaultAttributeModifiers() {
            var modifiers = super.getDefaultAttributeModifiers();
            return switch (suit) {
                case BEEKEEPER -> modifiers;
                case DIVING -> switch (getType()) {
                    case HELMET -> add(modifiers, Attributes.OXYGEN_BONUS, "dive_air", 4);
                    case CHESTPLATE -> add(add(modifiers, NeoForgeMod.SWIM_SPEED, "dive_chest", 0.2),
                            Attributes.SUBMERGED_MINING_SPEED, "dive_mining", 0.8);
                    case LEGGINGS -> add(modifiers, NeoForgeMod.SWIM_SPEED, "dive_legs", 0.3);
                    case BOOTS -> add(modifiers, NeoForgeMod.SWIM_SPEED, "dive_feet", 0.5);
                    default -> modifiers;
                };
                case HAZMAT -> switch (getType()) {
                    case HELMET -> add(modifiers, Attributes.OXYGEN_BONUS, "hazmat_air", 2);
                    case BOOTS -> add(modifiers, Attributes.SAFE_FALL_DISTANCE, "hazmat_fall", 6);
                    default -> modifiers;
                };
            };
        }

        private ItemAttributeModifiers add(ItemAttributeModifiers modifiers, Holder<Attribute> attribute, String name, double amount) {
            return modifiers.withModifierAdded(attribute, new AttributeModifier(id(name), amount,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.bySlot(getEquipmentSlot()));
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.field_armor." + suit.id).withStyle(ChatFormatting.GRAY));
        }
    }
}
