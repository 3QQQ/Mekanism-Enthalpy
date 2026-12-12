package dev.mekenthalpy.item.portable;

import dev.mekenthalpy.fluid.ExperienceFluid;
import dev.mekenthalpy.item.Holding;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

public final class ExperienceCrystalItem extends Item {
    static final int CAPACITY = 10_000;
    private static final int FLUID_PER_POINT = ExperienceFluid.MILLIBUCKETS_PER_POINT;
    static final int MAX_STORED = Integer.MAX_VALUE / FLUID_PER_POINT;

    ExperienceCrystalItem() {
        super(new Properties().stacksTo(1));
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return stack.is(Holding.CONTAINERS) || super.isEnchantable(stack);
    }

    @Override
    public int getEnchantmentValue() {
        return 5;
    }

    private static int capacity(ItemStack stack) {
        return Math.min(MAX_STORED, Holding.capacity(stack, CAPACITY));
    }

    private static int room(ItemStack stack, int stored) {
        return Math.max(0, capacity(stack) - stored);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (hand == InteractionHand.OFF_HAND) {
            if (!player.isSecondaryUseActive() || !player.getMainHandItem().isEmpty()) {
                return InteractionResultHolder.pass(stack);
            }
            if (player instanceof ServerPlayer owner) {
                boolean enabled = !collecting(stack);
                if (enabled) {
                    stack.set(PortableEquipment.CRYSTAL_COLLECTING, true);
                } else {
                    stack.remove(PortableEquipment.CRYSTAL_COLLECTING);
                }
                owner.displayClientMessage(collectionMode(enabled), true);
            }
        } else if (player instanceof ServerPlayer owner) {
            transfer(owner, stack, owner.isSecondaryUseActive());
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static void transfer(ServerPlayer player, ItemStack stack, boolean withdraw) {
        int level = player.experienceLevel;
        int next = player.getXpNeededForNextLevel();
        if (level < 0 || next <= 0) {
            return;
        }
        int progress = Math.clamp(Math.round(player.experienceProgress * next), 0, next - 1);
        int stored = points(stack);
        int change;
        if (withdraw) {
            change = Math.min(stored, next - progress);
            progress += change;
            if (progress == next) {
                level++;
                progress = 0;
            }
        } else {
            if (progress == 0 && level > 0) {
                // The preceding level has a different cost at each vanilla experience band.
                progress = next - (level > 30 ? 9 : level > 15 ? 5 : 2);
                level--;
            }
            change = -Math.min(room(stack, stored), progress);
            progress += change;
        }
        if (change == 0) {
            return;
        }
        player.setExperienceLevels(level);
        player.setExperiencePoints(progress);
        player.totalExperience = (int) Math.clamp((long) player.totalExperience + change, 0, Integer.MAX_VALUE);
        setPoints(stack, stored - change);
    }

    public static int collectRemaining(Player player, int points) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.is(PortableEquipment.EXPERIENCE_CRYSTAL.get()) && collecting(stack)) {
                int stored = points(stack);
                int added = Math.min(room(stack, stored), points);
                if (added > 0) {
                    setPoints(stack, stored + added);
                    return points - added;
                }
            }
        }
        return points;
    }

    private static boolean collecting(ItemStack stack) {
        return stack.getOrDefault(PortableEquipment.CRYSTAL_COLLECTING, false);
    }

    private static MutableComponent collectionMode(boolean enabled) {
        return Component.translatable(enabled ? "tooltip.mekenthalpy.crystal.collecting" : "tooltip.mekenthalpy.crystal.manual");
    }

    private static int points(ItemStack stack) {
        return Math.clamp(stack.getOrDefault(PortableEquipment.CRYSTAL_EXPERIENCE, 0), 0, MAX_STORED);
    }

    public static float fillFraction(ItemStack stack) {
        return Math.min(1F, (float) points(stack) / capacity(stack));
    }

    private static void setPoints(ItemStack stack, int amount) {
        if (amount > 0) {
            stack.set(PortableEquipment.CRYSTAL_EXPERIENCE, amount);
        } else {
            stack.remove(PortableEquipment.CRYSTAL_EXPERIENCE);
        }
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return points(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13F * fillFraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x91D34E;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.crystal.points", points(stack), capacity(stack)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.mekenthalpy.crystal.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(collectionMode(collecting(stack)).withStyle(ChatFormatting.GRAY));
    }

    record Tank(ItemStack getContainer) implements IFluidHandlerItem {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return tank == 0 ? fluid(points(getContainer)) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? capacity(getContainer) * FLUID_PER_POINT : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && FluidStack.isSameFluidSameComponents(stack, fluid(1));
        }

        @Override
        public int fill(FluidStack stack, FluidAction action) {
            if (!isFluidValid(0, stack)) {
                return 0;
            }
            int stored = points(getContainer);
            int added = Math.min(room(getContainer, stored), stack.getAmount() / FLUID_PER_POINT);
            if (added > 0 && action.execute()) {
                setPoints(getContainer, stored + added);
            }
            return added * FLUID_PER_POINT;
        }

        @Override
        public FluidStack drain(FluidStack stack, FluidAction action) {
            return isFluidValid(0, stack) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int amount, FluidAction action) {
            int stored = points(getContainer);
            int removed = Math.min(stored, amount / FLUID_PER_POINT);
            if (removed <= 0) {
                return FluidStack.EMPTY;
            }
            if (action.execute()) {
                setPoints(getContainer, stored - removed);
            }
            return fluid(removed);
        }

        private static FluidStack fluid(int points) {
            return points > 0 ? new FluidStack(ExperienceFluid.SOURCE.get(), points * FLUID_PER_POINT) : FluidStack.EMPTY;
        }
    }
}
