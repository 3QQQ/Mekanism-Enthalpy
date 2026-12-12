package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.fluid.PotionFluid;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.Holding;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mekanism.api.Action;
import mekanism.api.security.IBlockSecurityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public abstract class PotionEquipmentItem extends FieldEquipmentItem {
    // Four legacy doses represented a 250 mB bottle. Store half-millibuckets to preserve every possible remainder.
    static final int PER_MB = 2;
    private static final int LEGACY_DOSE_VOLUME = PotionFluid.BOTTLE * PER_MB / 4;
    private static final int BASE_DOSE_CAPACITY = 64;

    PotionEquipmentItem(String... modes) {
        super(50_000, 0, modes);
    }

    static int potionCapacity(ItemStack stack) {
        int upgraded = EquipmentAugment.capacity(BASE_DOSE_CAPACITY, integralProfile(stack).capacityMultiplier(),
                activePart(stack, EquipmentAugment::fluidStorage));
        return volumeCapacity(stack, upgraded);
    }

    private static int volumeCapacity(ItemStack stack, int doses) {
        return Math.min(Integer.MAX_VALUE / LEGACY_DOSE_VOLUME, Holding.capacity(stack, doses)) * LEGACY_DOSE_VOLUME;
    }

    static int volume(ItemStack stack) {
        return stack.getOrDefault(InnovationItems.POTION_VOLUME, stack.getOrDefault(InnovationItems.DOSES, 0) * LEGACY_DOSE_VOLUME);
    }

    static PotionContents contents(ItemStack stack) {
        return volume(stack) == 0 ? PotionContents.EMPTY : stack.getOrDefault(InnovationItems.POTION, PotionContents.EMPTY);
    }

    static void setVolume(ItemStack stack, int amount) {
        stack.remove(InnovationItems.DOSES);
        if (amount == 0) {
            stack.remove(InnovationItems.POTION_VOLUME);
            stack.remove(InnovationItems.POTION);
        } else {
            stack.set(InnovationItems.POTION_VOLUME, amount);
        }
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return super.canRemoveHardening(stack) && fitsCapacity(stack, 1);
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return type == AugmentType.FLUID || type == AugmentType.POTION || super.supportsAugment(type);
    }

    @Override
    protected boolean canRemoveAugment(ItemStack stack, EquipmentAugment augment) {
        return (!augment.fluidStorage() || fitsCapacity(stack, integralProfile(stack).capacityMultiplier()))
                && super.canRemoveAugment(stack, augment);
    }

    private static boolean fitsCapacity(ItemStack stack, int multiplier) {
        return volume(stack) <= volumeCapacity(stack, BASE_DOSE_CAPACITY * multiplier);
    }

    static PotionContents appliedContents(ItemStack stack, boolean arrow) {
        var potion = contents(stack);
        if (!potion.hasEffects()) {
            return potion;
        }
        var parts = activeAugments(stack).toList();
        int amplifier = parts.stream().mapToInt(EquipmentAugment::potionAmplifierBonus).sum();
        double duration = 1 + parts.stream().mapToDouble(part -> part.potionDurationMultiplier() - 1).sum();
        if (amplifier == 0 && duration == 1) {
            return potion;
        }
        var effects = new ArrayList<MobEffectInstance>();
        // The native arrow shortens base effects, but not custom effects. Preserve that reduction when baking a modified base effect.
        potion.potion().ifPresent(base -> base.value().getEffects().forEach(effect -> effects.add(boost(effect, amplifier, duration, arrow))));
        potion.customEffects().forEach(effect -> effects.add(boost(effect, amplifier, duration, false)));
        return new PotionContents(Optional.empty(), potion.customColor(), List.copyOf(effects));
    }

    private static MobEffectInstance boost(MobEffectInstance effect, int bonus, double durationMultiplier, boolean shortenAsArrow) {
        int amplifier = Math.max(effect.getAmplifier(), Math.min(3, effect.getAmplifier() + bonus));
        int duration = effect.getDuration();
        if (!effect.isInfiniteDuration() && !effect.getEffect().value().isInstantenous()) {
            int adjusted = (int) Math.min(72_000, Math.round(duration * durationMultiplier));
            duration = durationMultiplier < 1 ? Math.max(1, adjusted) : Math.max(duration, adjusted);
        }
        if (shortenAsArrow) {
            duration = Math.max(1, duration / 8);
        }
        return new MobEffectInstance(effect.getEffect(), duration, amplifier, effect.isAmbient(), effect.isVisible(),
                shortenAsArrow ? effect.isVisible() : effect.showIcon());
    }

    public int fillPotion(ItemStack device, FluidStack fluid, Action action) {
        if (fluid.getAmount() < PotionFluid.BOTTLE) {
            return 0;
        }
        var tank = new PotionDeviceTank(device);
        var bottle = fluid.copyWithAmount(PotionFluid.BOTTLE);
        if (tank.fill(bottle, FluidAction.SIMULATE) != PotionFluid.BOTTLE) {
            return 0;
        }
        return action.execute() ? tank.fill(bottle, FluidAction.EXECUTE) : PotionFluid.BOTTLE;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (player == null || player.isSpectator() || player.isShiftKeyDown()
                && !player.getItemInHand(otherHand(context.getHand())).isEmpty()
                || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, stack)) {
            return InteractionResult.PASS;
        }
        var connected = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
        if (connected == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && !IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, level, pos)) {
            return InteractionResult.FAIL;
        }
        var portable = new PotionDeviceTank(stack);
        var from = player.isShiftKeyDown() ? portable : connected;
        var to = player.isShiftKeyDown() ? connected : portable;
        return FluidUtil.tryFluidTransfer(to, from, PotionFluid.BOTTLE, !level.isClientSide).isEmpty()
                ? InteractionResult.PASS : InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var device = player.getItemInHand(hand);
        var otherHand = otherHand(hand);
        var offhand = player.getItemInHand(otherHand);
        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(device);
        }

        if (offhand.is(Items.POTION)) {
            var sample = offhand.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            var dose = PotionFluid.dose(sample, PotionFluid.BOTTLE);
            if (fillPotion(device, dose, Action.SIMULATE) != PotionFluid.BOTTLE) {
                return InteractionResultHolder.fail(device);
            }
            if (!level.isClientSide) {
                fillPotion(device, dose, Action.EXECUTE);
                player.setItemInHand(otherHand, ItemUtils.createFilledResult(offhand, player, new ItemStack(Items.GLASS_BOTTLE)));
            }
            return InteractionResultHolder.sidedSuccess(device, level.isClientSide);
        }
        if (offhand.is(Items.GLASS_BOTTLE) && volume(device) >= PotionFluid.BOTTLE * PER_MB && contents(device).hasEffects()) {
            if (!level.isClientSide) {
                var filled = new ItemStack(Items.POTION);
                filled.set(DataComponents.POTION_CONTENTS, contents(device));
                setVolume(device, volume(device) - PotionFluid.BOTTLE * PER_MB);
                player.setItemInHand(otherHand, ItemUtils.createFilledResult(offhand, player, filled));
            }
            return InteractionResultHolder.sidedSuccess(device, level.isClientSide);
        }
        return super.use(level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        var sample = contents(stack);
        if (sample.hasEffects()) {
            var display = new ItemStack(Items.POTION);
            display.set(DataComponents.POTION_CONTENTS, sample);
            tooltip.add(Component.translatable("tooltip.mekenthalpy.field.potion",
                    display.getHoverName(), showVolume(volume(stack)), showVolume(potionCapacity(stack))).withStyle(ChatFormatting.GRAY));
        }
    }

    private static String showVolume(int amount) {
        return amount / PER_MB + (amount % PER_MB == 0 ? "" : ".5");
    }

    static void apply(PotionContents contents, Player source, LivingEntity target) {
        contents.forEachEffect(effect -> {
            var type = effect.getEffect().value();
            if (type.isInstantenous()) {
                type.applyInstantenousEffect(source, source, target, effect.getAmplifier(), 1D);
            } else {
                target.addEffect(effect, source);
            }
        });
    }
}
