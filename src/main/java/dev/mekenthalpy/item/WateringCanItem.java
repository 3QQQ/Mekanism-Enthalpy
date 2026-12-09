package dev.mekenthalpy.item;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.crop.FertileSoil;
import dev.mekenthalpy.item.innovation.FieldEquipmentItem;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

public final class WateringCanItem extends FieldEquipmentItem {
    public static final int CAPACITY = 8_000;
    public static final int WATER_PER_USE = 125;
    private static final int BASE_MAXIMUM_RANGE = 2;
    private static final int REFILL = 1_000;
    private static final TagKey<Block> WATERABLE_PLANTS = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Enthalpy.MOD_ID, "waterable_plants"));

    WateringCanItem() {
        super(0, 0, "single");
    }

    static FluidHandlerItemStack contents(ItemStack stack) {
        int upgraded = EquipmentAugment.capacity(CAPACITY, integralProfile(stack).capacityMultiplier(),
                activePart(stack, EquipmentAugment::fluidStorage));
        return new FluidHandlerItemStack(CultivationItems.CAN_FLUID, stack, Holding.capacity(stack, CAPACITY, upgraded)) {
            @Override
            public boolean isFluidValid(int tank, FluidStack fluid) {
                return fluid.is(FluidTags.WATER);
            }

            @Override
            public boolean canFillFluidType(FluidStack fluid) {
                return isFluidValid(0, fluid);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                return getFluid().getAmount() >= getTankCapacity(0) ? 0 : super.fill(resource, action);
            }
        };
    }

    @Override
    public boolean supportsAugment(AugmentType type) {
        return type == AugmentType.FLUID || type == AugmentType.AREA;
    }

    @Override
    protected boolean canRemoveAugment(ItemStack stack, EquipmentAugment augment) {
        int integralCapacity = CAPACITY * integralProfile(stack).capacityMultiplier();
        return (!augment.fluidStorage() || contents(stack).getFluid().getAmount() <= Holding.capacity(stack, CAPACITY, integralCapacity))
                && super.canRemoveAugment(stack, augment);
    }

    @Override
    public boolean canRemoveHardening(ItemStack stack) {
        return super.canRemoveHardening(stack) && contents(stack).getFluid().getAmount() <= Holding.capacity(stack, CAPACITY, CAPACITY);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND)
                    .is(EquipmentIntegral.COMPONENTS)) {
                return super.use(level, player, hand);
            }
            if (!level.isClientSide) {
                int next = (range(stack) + 1) % (maximumRange(stack) + 1);
                stack.set(CultivationItems.CAN_RANGE, next);
                player.displayClientMessage(Component.translatable("message.mekenthalpy.watering_can.range", width(next)), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(pos).is(FluidTags.WATER)
                || !permitted(level, player, pos, hit.getDirection(), stack)) {
            return InteractionResultHolder.pass(stack);
        }
        var tank = contents(stack);
        var water = new FluidStack(Fluids.WATER, REFILL);
        if (tank.fill(water, FluidAction.SIMULATE) == 0) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            tank.fill(water, FluidAction.EXECUTE);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        if (player == null || player.isShiftKeyDown() || !permitted(level, player, pos, face, stack)) {
            return InteractionResult.PASS;
        }
        var source = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
        if (source == null) {
            return InteractionResult.PASS;
        }
        var transfer = FluidUtil.tryFluidTransfer(contents(stack), source, REFILL, !level.isClientSide);
        return transfer.isEmpty() ? InteractionResult.PASS : InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var face = context.getClickedFace();
        var stack = context.getItemInHand();
        if (!permitted(level, player, pos, face, stack)) {
            return InteractionResult.PASS;
        }
        var below = pos.below();
        var clicked = level.getBlockState(pos);
        var farm = !(clicked.getBlock() instanceof FarmBlock)
                && (level.getBlockState(below).getBlock() instanceof FarmBlock || waterablePlant(clicked)) ? below : pos;
        if (!(level.getBlockState(farm).getBlock() instanceof FarmBlock) && !waterablePlant(level.getBlockState(farm.above()))) {
            return InteractionResult.PASS;
        }
        var tank = contents(stack);
        int radius = range(stack);
        int width = radius + 1;
        int water = 25 * (width * width + 1);
        if (tank.getFluid().getAmount() < water) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            var targets = BlockPos.betweenClosedStream(farm.offset(-radius, 0, -radius), farm.offset(radius, 0, radius))
                    .filter(candidate -> server.isLoaded(candidate) && permitted(server, player, candidate, face, stack)
                            && permitted(server, player, candidate.above(), face, stack)
                            && (server.getBlockState(candidate).getBlock() instanceof FarmBlock
                                || waterablePlant(server.getBlockState(candidate.above()))))
                    .map(BlockPos::immutable).toList();
            if (targets.isEmpty()) {
                return InteractionResult.PASS;
            }
            tank.drain(water, FluidAction.EXECUTE);
            targets.forEach(candidate -> waterPlot(server, candidate));
            player.getCooldowns().addCooldown(this, 8);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void waterPlot(ServerLevel level, BlockPos farm) {
        var soil = level.getBlockState(farm);
        if (soil.getBlock() instanceof FarmBlock && soil.getValue(FarmBlock.MOISTURE) < 7) {
            level.setBlock(farm, soil.setValue(FarmBlock.MOISTURE, 7), Block.UPDATE_CLIENTS);
        }
        var plantPos = farm.above();
        var plant = level.getBlockState(plantPos);
        if (waterablePlant(plant)) {
            plant.randomTick(level, plantPos, level.random);
        }
    }

    private static boolean waterablePlant(BlockState state) {
        return FertileSoil.isGrowingCrop(state) || state.isRandomlyTicking()
                && (state.getBlock() instanceof BonemealableBlock || state.is(WATERABLE_PLANTS));
    }

    private static boolean permitted(Level level, Player player, BlockPos pos, Direction face, ItemStack stack) {
        return level.mayInteract(player, pos) && player.mayUseItemAt(pos, face, stack);
    }

    private static int range(ItemStack stack) {
        return Math.min(maximumRange(stack), stack.getOrDefault(CultivationItems.CAN_RANGE, 1));
    }

    private static int maximumRange(ItemStack stack) {
        return BASE_MAXIMUM_RANGE + areaBonus(stack);
    }

    private static String width(int radius) {
        int size = 2 * radius + 1;
        return size + "×" + size;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int radius = range(stack);
        var tank = contents(stack);
        tooltip.add(Component.translatable("tooltip.mekenthalpy.watering_can", tank.getFluid().getAmount(),
                tank.getTankCapacity(0), width(radius)).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, tooltip, flag);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        var tank = contents(stack);
        return Math.min(13, Math.round(13F * tank.getFluid().getAmount() / tank.getTankCapacity(0)));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x46A4DC;
    }
}
