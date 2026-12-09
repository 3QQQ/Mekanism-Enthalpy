package dev.mekenthalpy.material;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mekenthalpy.Enthalpy;
import mekanism.api.MekanismItemAbilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

@EventBusSubscriber(modid = Enthalpy.MOD_ID)
public final class ReinforcedGlassBlock extends TransparentBlock {
    private static final MapCodec<ReinforcedGlassBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), Finish.CODEC.fieldOf("finish").forGetter(block -> block.finish)
    ).apply(instance, ReinforcedGlassBlock::new));
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, Enthalpy.MOD_ID);
    private static final DeferredHolder<MobEffect, MobEffect> PHASE_ANCHORED =
            EFFECTS.register("phase_anchored", AnchorEffect::new);

    private final Finish finish;

    ReinforcedGlassBlock(Properties properties, Finish finish) {
        super(properties);
        this.finish = finish;
    }

    static void register(IEventBus bus) {
        EFFECTS.register(bus);
    }

    @Override
    protected MapCodec<ReinforcedGlassBlock> codec() {
        return CODEC;
    }

    @Override
    public boolean canEntityDestroy(BlockState state, BlockGetter level, BlockPos pos, Entity entity) {
        return false;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return finish == Finish.SIGNALUM;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        return finish == Finish.SIGNALUM ? 15 : 0;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        super.stepOn(level, pos, state, entity);
        applyContact(finish, level, entity);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        applyContact(finish, level, entity);
    }

    static void applyContact(Finish finish, Level level, Entity entity) {
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) {
            return;
        }
        switch (finish) {
            case LUMIUM -> {
                if (living.getType().is(EntityTypeTags.UNDEAD)) {
                    living.igniteForTicks(40);
                }
            }
            case ENDERIUM -> living.addEffect(new MobEffectInstance(PHASE_ANCHORED, 100, 0, false, false, false));
            default -> {
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.isShiftKeyDown() || !stack.canPerformAction(MekanismItemAbilities.WRENCH_DISMANTLE)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return ItemInteractionResult.FAIL;
        }
        if (!level.isClientSide() && level.removeBlock(pos, false) && !player.getAbilities().instabuild) {
            popResource(level, pos, new ItemStack(this));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @SubscribeEvent
    public static void limitNaturalTeleport(EntityTeleportEvent event) {
        if ((event instanceof EntityTeleportEvent.EnderEntity || event instanceof EntityTeleportEvent.EnderPearl
                || event instanceof EntityTeleportEvent.ChorusFruit)
                && event instanceof ICancellableEvent cancellable && event.getEntity() instanceof LivingEntity living
                && living.hasEffect(PHASE_ANCHORED)) {
            cancellable.setCanceled(true);
        }
    }

    enum Finish implements StringRepresentable {
        OBSIDIAN("obsidian", MapColor.COLOR_GRAY, 0),
        SIGNALUM("signalum", MapColor.COLOR_ORANGE, 7),
        LUMIUM("lumium", MapColor.COLOR_YELLOW, 15),
        ENDERIUM("enderium", MapColor.COLOR_CYAN, 3);

        static final Codec<Finish> CODEC = StringRepresentable.fromEnum(Finish::values);
        private final String id;
        private final MapColor color;
        private final int light;

        Finish(String id, MapColor color, int light) {
            this.id = id;
            this.color = color;
            this.light = light;
        }

        Properties properties() {
            return Properties.of().mapColor(color).strength(5, 1_000).sound(SoundType.GLASS).lightLevel(state -> light).noOcclusion();
        }

        Properties solidProperties() {
            return Properties.of().mapColor(color).strength(this == ENDERIUM ? 25 : 5, this == ENDERIUM ? 30 : 6)
                    .sound(this == ENDERIUM ? SoundType.LODESTONE : SoundType.METAL).lightLevel(state -> light).noOcclusion()
                    .requiresCorrectToolForDrops();
        }

        @Override
        public String getSerializedName() {
            return id;
        }
    }

    private static final class AnchorEffect extends MobEffect {
        private AnchorEffect() {
            super(MobEffectCategory.NEUTRAL, 0x257C75);
        }
    }
}
