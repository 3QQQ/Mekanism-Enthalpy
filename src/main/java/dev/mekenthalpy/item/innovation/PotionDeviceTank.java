package dev.mekenthalpy.item.innovation;

import dev.mekenthalpy.fluid.PotionFluid;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

final class PotionDeviceTank implements IFluidHandlerItem {
    private final ItemStack stack;

    PotionDeviceTank(ItemStack stack) {
        this.stack = stack;
    }

    @Override
    public ItemStack getContainer() {
        return stack;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        int amount = PotionEquipmentItem.volume(stack) / PotionEquipmentItem.PER_MB;
        var potion = PotionEquipmentItem.contents(stack);
        return tank == 0 && amount > 0 && potion.hasEffects() ? PotionFluid.dose(potion, amount) : FluidStack.EMPTY;
    }

    @Override
    public int getTankCapacity(int tank) {
        return tank == 0 ? PotionEquipmentItem.potionCapacity(stack) / PotionEquipmentItem.PER_MB : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack resource) {
        var potion = PotionFluid.contents(resource);
        return tank == 0 && potion.hasEffects() && FluidStack.isSameFluidSameComponents(resource, PotionFluid.dose(potion, 1))
                && (PotionEquipmentItem.volume(stack) == 0 || PotionEquipmentItem.contents(stack).equals(potion));
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        if (stack.getCount() != 1 || !isFluidValid(0, resource)) {
            return 0;
        }
        int current = PotionEquipmentItem.volume(stack);
        int space = Math.max(0, PotionEquipmentItem.potionCapacity(stack) - current) / PotionEquipmentItem.PER_MB;
        int accepted = Math.min(space, resource.getAmount());
        if (accepted > 0 && action.execute()) {
            stack.set(InnovationItems.POTION, PotionFluid.contents(resource));
            PotionEquipmentItem.setVolume(stack, current + accepted * PotionEquipmentItem.PER_MB);
        }
        return accepted;
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return FluidStack.isSameFluidSameComponents(resource, getFluidInTank(0)) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override
    public FluidStack drain(int limit, FluidAction action) {
        if (stack.getCount() != 1 || limit <= 0) {
            return FluidStack.EMPTY;
        }
        var available = getFluidInTank(0);
        var drained = available.copyWithAmount(Math.min(limit, available.getAmount()));
        if (!drained.isEmpty() && action.execute()) {
            PotionEquipmentItem.setVolume(stack, PotionEquipmentItem.volume(stack) - drained.getAmount() * PotionEquipmentItem.PER_MB);
        }
        return drained;
    }
}
