package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.integration.curios.CuriosEquipment;
import dev.mekenthalpy.item.EquipmentAugment;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.item.filter.EquipmentFluidTank;
import dev.mekenthalpy.item.filter.IngressFilter;
import dev.mekenthalpy.item.filter.IngressFilterItem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

public final class PortableReservoirItem extends FieldEquipmentItem {
    private static final int CAPACITY = 32_000;
    private static final int BUCKET = 1_000;

    PortableReservoirItem() {
        super(0, 0, "fill", "empty", "refill");
    }

    static FluidHandlerItemStack tank(ItemStack stack) {
        int upgraded = EquipmentAugment.capacity(CAPACITY, integralProfile(stack).capacityMultiplier(),
                activePart(stack, EquipmentAugment::fluidStorage));
        int capacity = Holding.capacity(stack, CAPACITY, upgraded);
        return new EquipmentFluidTank(InnovationItems.FLUID, stack, capacity, () -> EquipmentAugment.filter(rating(stack) > 1,
                activePart(stack, part -> part.part().getItem() instanceof IngressFilterItem), IngressFilter.Kind.FLUID));
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return type == AugmentType.FLUID || type == AugmentType.FLUID_FILTER;
    }

    @Override
    public int augmentSlots() {
        return 2;
    }

    @Override
    protected boolean canRemoveAugment(ItemStack stack, EquipmentAugment augment) {
        int base = CAPACITY * integralProfile(stack).capacityMultiplier();
        return (!augment.fluidStorage() || tank(stack).getFluid().getAmount() <= Holding.capacity(stack, CAPACITY, base))
                && super.canRemoveAugment(stack, augment);
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return super.canRemoveHardening(stack) && tank(stack).getFluid().getAmount() <= Holding.capacity(stack, CAPACITY, CAPACITY);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        var other = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
        if (other == null) {
            return InteractionResult.PASS;
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, stack)) {
            return InteractionResult.FAIL;
        }
        var tank = tank(stack);
        var transfer = mode(stack) == 0 ? FluidUtil.tryFluidTransfer(tank, other, BUCKET, !level.isClientSide)
                : FluidUtil.tryFluidTransfer(other, tank, BUCKET, !level.isClientSide);
        return transfer.isEmpty() ? InteractionResult.FAIL : InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var stack = context.getItemInHand();
        if (player == null || player.isShiftKeyDown() || mode(stack) == 0) {
            return InteractionResult.PASS;
        }
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        var tank = tank(stack);
        var target = pos.relative(face);
        var sample = tank.getFluid();
        if (sample.getAmount() < BUCKET || !level.mayInteract(player, pos) || !level.mayInteract(player, target)
                || !player.mayUseItemAt(target, face, stack)
                || !level.isLoaded(target) || level.getBlockState(target).getFluidState().isSource()) {
            return InteractionResult.FAIL;
        }
        if (level.isClientSide || FluidUtil.tryPlaceFluid(player, level, context.getHand(), target, tank, sample.copyWithAmount(BUCKET))) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.FAIL;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }
        if (mode(stack) != 0) {
            return InteractionResultHolder.pass(stack);
        }
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(pos).isSource()
                || !(level.getBlockState(pos).getBlock() instanceof BucketPickup)
                || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return InteractionResultHolder.pass(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.success(stack);
        }
        var result = FluidUtil.tryPickUpFluid(stack, player, level, pos, hit.getDirection());
        return result.isSuccess() ? InteractionResultHolder.consume(result.getResult()) : InteractionResultHolder.pass(stack);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player) || player.isSpectator()
                || mode(stack) != 2 || level.getGameTime() % 5 != 0) {
            return;
        }
        var source = tank(stack);
        int budget = transferLimit(stack, BUCKET);
        for (var target : player.getHandSlots()) {
            if (refill(source, target, budget)) {
                return;
            }
        }
        for (var target : player.getArmorSlots()) {
            if (refill(source, target, budget)) {
                return;
            }
        }
        var equipped = CuriosEquipment.equipped(player);
        for (int i = 0; equipped != null && i < equipped.getSlots(); i++) {
            if (refill(source, equipped.getStackInSlot(i), budget)) {
                return;
            }
        }
    }

    private static boolean refill(FluidHandlerItemStack source, ItemStack target, int budget) {
        if (target.isEmpty() || target.getItem() instanceof PortableReservoirItem || target.getItem() instanceof BucketItem) {
            return false;
        }
        var handler = target.getCapability(Capabilities.FluidHandler.ITEM);
        return handler != null && handler.getContainer() == target && !FluidUtil.tryFluidTransfer(handler, source, budget, true).isEmpty();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        var tank = tank(stack);
        return Math.min(13, Math.round(13F * tank.getFluid().getAmount() / tank.getTankCapacity(0)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x529CD4;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        var tank = tank(stack);
        FluidStack fluid = tank.getFluid();
        tooltip.add(Component.translatable("tooltip.mekenthalpy.field.fluid", fluid.isEmpty()
                ? Component.translatable("tooltip.mekenthalpy.field.empty") : fluid.getHoverName(),
                fluid.getAmount(), tank.getTankCapacity(0)).withStyle(ChatFormatting.GRAY));
    }
}
