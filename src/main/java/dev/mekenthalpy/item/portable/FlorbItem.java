package dev.mekenthalpy.item.portable;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple;

public final class FlorbItem extends Item {
    FlorbItem() {
        super(new Properties().stacksTo(16));
    }

    static FluidHandlerItemStackSimple tank(ItemStack stack) {
        return new FluidHandlerItemStackSimple(PortableEquipment.FLORB_FLUID, stack, FluidType.BUCKET_VOLUME) {
            @Override
            public boolean canFillFluidType(FluidStack fluid) {
                return !fluid.isEmpty() && fluid.getFluid().isSource(fluid.getFluid().defaultFluidState())
                        && !fluid.getFluid().defaultFluidState().createLegacyBlock().isAir();
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack fluid) {
                return tank == 0 && canFillFluidType(fluid);
            }
        };
    }

    public static FluidStack contents(ItemStack stack) {
        return tank(stack).getFluid();
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        var target = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
        if (player == null || target == null || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (!level.mayInteract(player, pos) || !player.mayUseItemAt(pos, face, stack)) {
            return InteractionResult.FAIL;
        }
        return level.isClientSide || FluidUtil.interactWithFluidHandler(player, context.getHand(), target)
                ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.FAIL;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (!contents(stack).isEmpty()) {
            if (level.isClientSide) {
                return InteractionResultHolder.success(stack);
            }
            var projectile = PortableEquipment.THROWN_FLORB.get().create(level);
            if (projectile == null) {
                return InteractionResultHolder.fail(stack);
            }
            projectile.releaseFrom(player, stack);
            if (!level.addFreshEntity(projectile)) {
                return InteractionResultHolder.fail(stack);
            }
            stack.consume(1, player);
            return InteractionResultHolder.consume(stack);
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
        return result.isSuccess()
                ? InteractionResultHolder.consume(ItemUtils.createFilledResult(stack, player, result.getResult()))
                : InteractionResultHolder.pass(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var fluid = contents(stack);
        if (!fluid.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.florb.contents", fluid.getHoverName(), fluid.getAmount())
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
