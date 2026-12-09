package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.integration.curios.CuriosEquipment;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class PortableCapacitorItem extends FieldEquipmentItem {
    @Override
    public int augmentSlots() {
        return 2;
    }
    private static final int EQUIPMENT = 2;
    private static final int ALL = 3;

    PortableCapacitorItem() {
        super(500_000, 2_000, "off", "hands", "equipment", "inventory", "backpack");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            return super.use(level, player, hand);
        }
        var stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            boolean pause = mode(stack) != 0 && !paused(stack);
            if (pause) {
                stack.set(InnovationItems.CHARGING_PAUSED, true);
                player.displayClientMessage(Component.translatable("tooltip.mekenthalpy.field.charging_paused"), true);
            } else {
                if (mode(stack) == 0) {
                    stack.set(InnovationItems.MODE, EQUIPMENT);
                }
                stack.remove(InnovationItems.CHARGING_PAUSED);
                player.displayClientMessage(Component.translatable("message.mekenthalpy.field.charging", modeLabel(stack)), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (mode(stack) != 0 && paused(stack)) {
            tooltip.add(Component.translatable("tooltip.mekenthalpy.field.charging_paused").withStyle(ChatFormatting.GRAY));
        }
    }

    private static boolean paused(ItemStack stack) {
        return stack.getOrDefault(InnovationItems.CHARGING_PAUSED, false);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        int mode = mode(stack);
        if (level.isClientSide || !(entity instanceof Player player) || player.isSpectator() || mode == 0 || paused(stack)) {
            return;
        }
        var source = energy(stack);
        int budget = source.extractEnergy(Integer.MAX_VALUE, true);
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && budget > 0; i++) {
            var target = inventory.getItem(i);
            boolean held = i == inventory.selected || target == player.getOffhandItem();
            boolean eligible = switch (mode) {
                case 1 -> held;
                case EQUIPMENT -> held || i >= inventory.items.size();
                case ALL -> true;
                default -> i < inventory.items.size();
            };
            if (eligible) {
                budget -= charge(target, source, budget);
            }
        }
        if (budget > 0 && (mode == EQUIPMENT || mode == ALL)) {
            var equipped = CuriosEquipment.equipped(player);
            for (int i = 0; equipped != null && i < equipped.getSlots() && budget > 0; i++) {
                budget -= charge(equipped.getStackInSlot(i), source, budget);
            }
        }
    }

    private static int charge(ItemStack target, IEnergyStorage source, int budget) {
        if (target.isEmpty() || target.getItem() instanceof PortableCapacitorItem) {
            return 0;
        }
        var sink = target.getCapability(Capabilities.EnergyStorage.ITEM);
        if (sink == null || !sink.canReceive()) {
            return 0;
        }
        int received = Math.min(budget, sink.receiveEnergy(budget, false));
        return received > 0 ? source.extractEnergy(received, false) : 0;
    }
}
