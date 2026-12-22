package dev.mekenthalpy.item.innovation;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import mekanism.api.security.IItemSecurityUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

public final class IndustrialTool extends FieldEquipmentItem {
    enum Kind { TRANSFER, PUMP, CHILL, IGNITE, SPONGE }
    private final Kind kind;

    IndustrialTool(Kind kind, String... modes) {
        super(kind == Kind.SPONGE ? 0 : 80000, 4000, 4000, modes);
        this.kind = kind;
    }

    static FluidHandlerItemStack tank(ItemStack stack) {
        boolean lava = stack.is(InnovationItems.SPONGE.get());
        return new FluidHandlerItemStack(InnovationItems.FLUID, stack, lava ? 16000 : 8000) {
            @Override public boolean canFillFluidType(FluidStack fluid) {
                return (!lava || fluid.is(Fluids.LAVA)) && super.canFillFluidType(fluid);
            }
            @Override public boolean isFluidValid(int index, FluidStack fluid) { return index == 0 && canFillFluidType(fluid); }
        };
    }

    public static float fillForModel(ItemStack stack) {
        if (!stack.has(InnovationItems.FLUID.get())) return 0;
        var tank = tank(stack);
        int amount = tank.getFluid().getAmount();
        return amount == 0 ? 0 : amount >= tank.getTankCapacity(0) ? 1 : .5F;
    }

    private static boolean allowed(Level level, Player user, BlockPos pos, Direction face, ItemStack stack) {
        return user != null && user.mayBuild() && !user.isSpectator() && level.isLoaded(pos)
              && level.getWorldBorder().isWithinBounds(pos) && !level.isOutsideBuildHeight(pos)
              && level.mayInteract(user, pos) && user.mayUseItemAt(pos, face, stack);
    }

    private boolean transfer(ItemStack tool, IEnergyStorage other, boolean simulate) {
        var local = energy(tool);
        boolean take = mode(tool) == 0;
        var source = take ? other : local;
        var sink = take ? local : other;
        int offered = source.extractEnergy(transferLimit(tool, 4000), true);
        int amount = offered <= 0 ? 0 : sink.receiveEnergy(offered, true);
        if (amount <= 0 || amount > offered || source.extractEnergy(amount, true) != amount) return false;
        if (simulate) return true;
        int sent = source.extractEnergy(amount, false);
        int received = sink.receiveEnergy(sent, false);
        if (received < sent) source.receiveEnergy(sent - received, false);
        return received > 0;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext ctx) {
        if (ctx.getPlayer() == null || ctx.getPlayer().isShiftKeyDown()) return InteractionResult.PASS;
        var level = ctx.getLevel();
        var pos = ctx.getClickedPos();
        var side = ctx.getClickedFace();
        if (!allowed(level, ctx.getPlayer(), pos, side, stack)) return InteractionResult.FAIL;
        boolean success;
        if (kind == Kind.TRANSFER) {
            var external = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
            if (external == null) return InteractionResult.PASS;
            success = transfer(stack, external, level.isClientSide);
        } else if (kind == Kind.SPONGE || kind == Kind.PUMP) {
            var external = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
            if (external == null) return InteractionResult.PASS;
            boolean empty = kind == Kind.SPONGE || mode(stack) == 2;
            if (!empty && remainingEnergy(stack) < 100) return InteractionResult.FAIL;
            var tank = tank(stack);
            var moved = empty ? FluidUtil.tryFluidTransfer(external, tank, 1000, !level.isClientSide)
                  : FluidUtil.tryFluidTransfer(tank, external, 1000, !level.isClientSide);
            success = !moved.isEmpty();
            if (success && !empty && !level.isClientSide) spend(stack, 100);
        } else return InteractionResult.PASS;
        return success ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.FAIL;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        var user = ctx.getPlayer();
        if (user == null || user.isShiftKeyDown()) return InteractionResult.PASS;
        var stack = ctx.getItemInHand();
        Level level = ctx.getLevel();
        var pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        if (kind == Kind.PUMP && mode(stack) == 2) {
            if (!allowed(level, user, pos, ctx.getClickedFace(), stack) || level.getFluidState(pos).isSource()) return InteractionResult.FAIL;
            var tank = tank(stack);
            if (tank.getFluid().getAmount() < 1000) return InteractionResult.FAIL;
            return level.isClientSide || FluidUtil.tryPlaceFluid(user, level, ctx.getHand(), pos, tank,
                  tank.getFluid().copyWithAmount(1000)) ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.FAIL;
        }
        if (kind != Kind.IGNITE) return InteractionResult.PASS;
        if (remainingEnergy(stack) < 100 || !allowed(level, user, pos, ctx.getClickedFace(), stack)
              || !BaseFireBlock.canBePlacedAt(level, pos, user.getDirection())) return InteractionResult.FAIL;
        // This useOn path is covered by NeoForge's normal placement transaction.
        if (!level.isClientSide) {
            if (!level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos))) return InteractionResult.FAIL;
            spend(stack, 100);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var tool = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) return super.use(level, player, hand);
        if (kind == Kind.TRANSFER) {
            var other = player.getItemInHand(otherHand(hand));
            if (other.getCount() == 1 && IItemSecurityUtils.INSTANCE.canAccess(player, other)) {
                var energy = other.getCapability(Capabilities.EnergyStorage.ITEM);
                if (energy != null && transfer(tool, energy, level.isClientSide)) return InteractionResultHolder.sidedSuccess(tool, level.isClientSide);
            }
            return InteractionResultHolder.pass(tool);
        }
        if (kind == Kind.IGNITE || kind == Kind.PUMP && mode(tool) == 2) return InteractionResultHolder.pass(tool);
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).isSource())
            return InteractionResultHolder.pass(tool);
        if (level instanceof ServerLevel server && !collect(server, player, tool, hit.getBlockPos(), hit.getDirection()))
            return InteractionResultHolder.fail(tool);
        return InteractionResultHolder.sidedSuccess(tool, level.isClientSide);
    }

    private boolean collect(ServerLevel world, Player player, ItemStack tool, BlockPos start, Direction face) {
        var first = world.getFluidState(start).getType();
        int cap = kind == Kind.SPONGE ? 16 : mode(tool) == 1 ? 8 : 1;
        int cost = kind == Kind.SPONGE ? 0 : kind == Kind.CHILL ? 400 : 100;
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        int moved = 0;
        while (!queue.isEmpty() && moved < cap && remainingEnergy(tool) >= cost) {
            var pos = queue.removeFirst();
            if (!seen.add(pos) || !allowed(world, player, pos, face, tool)) continue;
            var state = world.getBlockState(pos);
            var fluid = state.getFluidState();
            if (!(state.getBlock() instanceof LiquidBlock) || !fluid.isSource() || fluid.getType() != first) continue;
            if (kind == Kind.CHILL && first != Fluids.WATER && first != Fluids.LAVA) continue;
            var dose = new FluidStack(first, 1000);
            var tank = tank(tool);
            if (kind != Kind.CHILL && tank.fill(dose, FluidAction.SIMULATE) != 1000) break;
            if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(world, pos, state, player)).isCanceled()
                  || world.getBlockState(pos) != state) continue;
            var result = kind != Kind.CHILL ? Blocks.AIR : first == Fluids.WATER
                  ? (dev.mekenthalpy.config.FieldToolServerConfig.permanentIce() ? Blocks.ICE : Blocks.FROSTED_ICE)
                  : (dev.mekenthalpy.config.FieldToolServerConfig.permanentObsidian() ? Blocks.OBSIDIAN
                        : dev.mekenthalpy.elemental.EnthalpyElementals.COOLED_LAVA.get());
            var before = BlockSnapshot.create(world.dimension(), world, pos);
            if (!world.setBlock(pos, result.defaultBlockState(), Block.UPDATE_CLIENTS)) continue;
            if (kind == Kind.CHILL && EventHooks.onBlockPlace(player, before, face)) {
                before.restore();
                continue;
            }
            if (kind != Kind.CHILL && tank.fill(dose, FluidAction.EXECUTE) != 1000) {
                before.restore();
                break;
            }
            if (result == Blocks.FROSTED_ICE) world.scheduleTick(pos, Blocks.FROSTED_ICE, 80);
            world.updateNeighborsAt(pos, result);
            if (cost > 0) spend(tool, cost);
            moved++;
            if (moved < cap) for (var side : Direction.values()) queue.add(pos.relative(side));
        }
        return moved > 0;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("tooltip." + getDescriptionId()));
        if (kind == Kind.PUMP || kind == Kind.SPONGE) {
            var tank = tank(stack);
            if (!tank.getFluid().isEmpty()) lines.add(Component.translatable("tool.mekenthalpy.contents",
                  tank.getFluid().getHoverName(), tank.getFluid().getAmount(), tank.getTankCapacity(0)));
        }
    }
}
