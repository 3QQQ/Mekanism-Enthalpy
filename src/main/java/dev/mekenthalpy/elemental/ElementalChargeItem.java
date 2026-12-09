package dev.mekenthalpy.elemental;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.config.FieldToolServerConfig;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.EntityStruckByLightningEvent;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class ElementalChargeItem extends Item {
    private static final String FIELD_LIGHTNING = "mekenthalpy_field_lightning";
    private final ElementKind kind;

    ElementalChargeItem(ElementKind kind) {
        super(new Properties());
        this.kind = kind;
    }

    static void registerDispensers() {
        for (var kind : ElementKind.values()) {
            DispenserBlock.registerBehavior(EnthalpyElementals.charge(kind), new DefaultDispenseItemBehavior() {
                @Override
                protected ItemStack execute(BlockSource source, ItemStack stack) {
                    var direction = source.state().getValue(DispenserBlock.FACING);
                    var position = DispenserBlock.getDispensePosition(source);
                    var bolt = EnthalpyElementals.bolt(kind).create(source.level());
                    if (bolt != null) {
                        bolt.setPos(position.x(), position.y(), position.z());
                        bolt.shoot(direction.getStepX(), direction.getStepY(), direction.getStepZ(), 0.9F, 1);
                        if (source.level().addFreshEntity(bolt)) {
                            stack.shrink(1);
                        }
                    }
                    return stack;
                }
            });
        }
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return switch (kind) {
            case BASALZ -> excavate(context);
            case BLITZ -> summonLightning(context);
            case BLIZZ -> InteractionResult.PASS;
        };
    }

    private static InteractionResult excavate(UseOnContext context) {
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        if (!permitted(context, pos) || state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0
                || !(state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL))) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)
                || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                || CommonHooks.fireBlockBreak(player.serverLevel(), player.gameMode.getGameModeForPlayer(), player, pos, state).isCanceled()
                || !level.getBlockState(pos).equals(state) || !level.destroyBlock(pos, false, player)) {
            return InteractionResult.FAIL;
        }
        if (!player.hasInfiniteMaterials()) {
            Block.dropResources(state, level, pos, null, player, ItemStack.EMPTY);
        }
        return spent(context);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (kind != ElementKind.BLIZZ) {
            return InteractionResult.PASS;
        }
        var level = context.getLevel();
        var clicked = context.getClickedPos();
        var state = level.getBlockState(clicked);
        if (CampfireBlock.isLitCampfire(state)) {
            if (!permitted(context, clicked)) {
                return InteractionResult.FAIL;
            }
            if (level.isClientSide) {
                return InteractionResult.SUCCESS;
            }
            if (level.setBlockAndUpdate(clicked, state.setValue(BlockStateProperties.LIT, false))) {
                return spent(context);
            }
            return InteractionResult.FAIL;
        }

        var target = clicked.relative(context.getClickedFace());
        if (!permitted(context, target)) {
            return InteractionResult.FAIL;
        }
        state = level.getBlockState(target);
        var replacement = coldReplacement(context, target, state);
        if (replacement == null || !level.isUnobstructed(replacement, target, CollisionContext.empty())) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!level.setBlockAndUpdate(target, replacement)) {
            return InteractionResult.FAIL;
        }
        if (replacement.is(Blocks.FROSTED_ICE)) {
            level.scheduleTick(target, Blocks.FROSTED_ICE, 80);
        }
        return spent(context);
    }

    private static BlockState coldReplacement(UseOnContext context, BlockPos target, BlockState state) {
        var level = context.getLevel();
        if (state.is(BlockTags.FIRE)) {
            return Blocks.AIR.defaultBlockState();
        }
        if (state.getFluidState().isSource()) {
            if (state.is(Blocks.WATER)) {
                return (!level.isClientSide && FieldToolServerConfig.permanentIce() ? Blocks.ICE : Blocks.FROSTED_ICE).defaultBlockState();
            }
            if (state.is(Blocks.LAVA)) {
                return (!level.isClientSide && FieldToolServerConfig.permanentObsidian()
                        ? Blocks.OBSIDIAN : EnthalpyElementals.COOLED_LAVA.get()).defaultBlockState();
            }
        }
        var snow = Blocks.SNOW.defaultBlockState();
        return state.isAir() && snow.canSurvive(level, target) ? snow : null;
    }

    private static InteractionResult summonLightning(UseOnContext context) {
        var level = context.getLevel();
        var target = context.getClickedPos().relative(context.getClickedFace());
        if (!permitted(context, target) || !level.dimensionType().hasSkyLight()
                || level.getHeight(Heightmap.Types.MOTION_BLOCKING, target.getX(), target.getZ()) > target.getY()) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.FAIL;
        }
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) {
            return InteractionResult.FAIL;
        }
        bolt.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
        bolt.setCause(player);
        bolt.getPersistentData().putBoolean(FIELD_LIGHTNING, true);
        return level.addFreshEntity(bolt) ? spent(context) : InteractionResult.FAIL;
    }

    @SubscribeEvent
    public static void protectCaster(EntityStruckByLightningEvent event) {
        var lightning = event.getLightning();
        if (lightning.getPersistentData().getBoolean(FIELD_LIGHTNING) && lightning.getCause() == event.getEntity()) {
            event.setCanceled(true);
        }
    }

    private static boolean permitted(UseOnContext context, BlockPos pos) {
        var level = context.getLevel();
        var player = context.getPlayer();
        return player != null && !player.isSpectator() && level.isLoaded(pos) && level.getWorldBorder().isWithinBounds(pos)
                && !level.isOutsideBuildHeight(pos) && level.mayInteract(player, pos)
                && player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand());
    }

    private static InteractionResult spent(UseOnContext context) {
        Player player = context.getPlayer();
        context.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.field_charge." + kind.id).withStyle(ChatFormatting.GRAY));
    }
}
