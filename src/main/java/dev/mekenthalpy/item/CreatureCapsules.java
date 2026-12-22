package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CreatureCapsules {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    public static final DeferredItem<Item> EMPTY = ITEMS.register("capture_capsule", EmptyCapsule::new);
    private static final TagKey<EntityType<?>> ALLOWED = TagKey.create(Registries.ENTITY_TYPE,
          ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "capturable"));

    // A separate item per species keeps the existing centrifuge's ingredient and JEI paths intact.
    public enum Species {
        COW(EntityType.COW), PIG(EntityType.PIG), SHEEP(EntityType.SHEEP), CHICKEN(EntityType.CHICKEN),
        ZOMBIE(EntityType.ZOMBIE), SPIDER(EntityType.SPIDER), CREEPER(EntityType.CREEPER),
        BLAZE(EntityType.BLAZE), SLIME(EntityType.SLIME), MAGMA_CUBE(EntityType.MAGMA_CUBE);

        public final EntityType<? extends Mob> type;
        public final DeferredItem<Item> filled;

        Species(EntityType<? extends Mob> type) {
            this.type = type;
            filled = ITEMS.register("captured_" + EntityType.getKey(type).getPath(), () -> new OccupiedCapsule(this));
        }
    }

    public static void register(IEventBus bus) {
        Species.values();
        ITEMS.register(bus);
    }

    public static boolean occupied(ItemStack stack) { return stack.getItem() instanceof OccupiedCapsule; }

    private static Species species(Mob mob) {
        for (var entry : Species.values()) if (entry.type == mob.getType()) return entry;
        return null;
    }

    public static boolean eligible(Mob mob) {
        if (species(mob) == null || !mob.getType().is(ALLOWED) || !mob.isAlive() || mob.isBaby()
              || mob.isPassenger() || mob.isVehicle() || mob.isLeashed() || mob.hasCustomName()
              || mob.isPersistenceRequired() || mob.isInvulnerable() || mob instanceof Animal a && a.isInLove()) return false;
        for (var slot : EquipmentSlot.values()) if (!mob.getItemBySlot(slot).isEmpty()) return false;
        var data = mob.getPersistentData();
        return data.isEmpty() && mob.getTags().isEmpty();
    }

    public static ItemStack capture(ServerLevel level, Player actor, Mob mob, boolean automated) {
        if (mob.level() != level || !eligible(mob) || !level.mayInteract(actor, mob.blockPosition())) return ItemStack.EMPTY;
        if (automated && CommonHooks.onInteractEntity(actor, mob, InteractionHand.MAIN_HAND) != null) return ItemStack.EMPTY;
        if (!eligible(mob)) return ItemStack.EMPTY;
        var state = mob.saveWithoutId(new CompoundTag());
        if (state.contains("Items") || state.contains("Inventory") || state.contains("Passengers")) return ItemStack.EMPTY;
        var capsule = species(mob).filled.toStack();
        var payload = new CompoundTag();
        payload.put("mekenthalpy_mob", state);
        capsule.set(DataComponents.CUSTOM_DATA, CustomData.of(payload));
        mob.discard();
        return capsule;
    }

    private static final class EmptyCapsule extends Item {
        EmptyCapsule() { super(new Properties().stacksTo(16)); }

        @Override
        public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (!(target instanceof Mob mob) || !eligible(mob) || !player.mayBuild()) return InteractionResult.PASS;
            if (mob.level() instanceof ServerLevel level) {
                var caught = capture(level, player, mob, false);
                if (caught.isEmpty()) return InteractionResult.FAIL;
                if (!player.hasInfiniteMaterials()) stack.shrink(1);
                if (stack.isEmpty()) player.setItemInHand(hand, caught);
                else player.getInventory().placeItemBackInInventory(caught);
            }
            return InteractionResult.sidedSuccess(mob.level().isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.capture_capsule"));
        }
    }

    private static final class OccupiedCapsule extends Item {
        private final Species species;
        OccupiedCapsule(Species species) {
            super(new Properties().stacksTo(1));
            this.species = species;
        }

        @Override
        public InteractionResult useOn(UseOnContext ctx) {
            var player = ctx.getPlayer();
            if (player == null || !player.mayBuild()) return InteractionResult.FAIL;
            var stack = ctx.getItemInHand();
            var data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) return InteractionResult.FAIL;
            if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
            if (!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(pos)
                  || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, ctx.getClickedFace(), stack)) return InteractionResult.FAIL;
            var state = data.copyTag().getCompound("mekenthalpy_mob");
            if (!state.hasUUID("UUID")) return InteractionResult.FAIL;
            for (var world : level.getServer().getAllLevels()) {
                if (world.getEntity(state.getUUID("UUID")) != null) return InteractionResult.FAIL;
            }
            var mob = species.type.create(level);
            if (mob == null) return InteractionResult.FAIL;
            mob.load(state);
            mob.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, player.getYRot(), 0);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.fallDistance = 0;
            if (!mob.isAlive() || !level.noCollision(mob) || !level.isUnobstructed(mob)
                  || !level.addFreshEntity(mob)) return InteractionResult.FAIL;
            player.setItemInHand(ctx.getHand(), EMPTY.toStack());
            return InteractionResult.CONSUME;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.captured"));
        }
    }

    private CreatureCapsules() {}
}
