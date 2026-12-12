package dev.mekenthalpy.integration.thermal;

import cofh.core.util.helpers.FluidHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;

public final class ThermalBottleTransfer {
    private static final int BOTTLE_VOLUME = 250;

    private ThermalBottleTransfer() {
    }

    public static boolean accepts(ItemStack stack) {
        return stack.is(Items.GLASS_BOTTLE) || FluidHelper.BOTTLE_DRAIN_MAP.containsKey(stack.getItem());
    }

    public static FluidStack contained(ItemStack stack) {
        var drain = FluidHelper.BOTTLE_DRAIN_MAP.get(stack.getItem());
        return drain == null ? FluidStack.EMPTY : drain.apply(stack);
    }

    public static ItemStack empty(ItemStack stack, IFluidHandler tank) {
        var fluid = contained(stack);
        if (fluid.getAmount() != BOTTLE_VOLUME || tank.fill(fluid, FluidAction.SIMULATE) != BOTTLE_VOLUME) {
            return ItemStack.EMPTY;
        }
        tank.fill(fluid, FluidAction.EXECUTE);
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    public static ItemStack fill(ItemStack stack, IFluidHandler tank) {
        if (!stack.is(Items.GLASS_BOTTLE)) {
            return ItemStack.EMPTY;
        }
        var fluid = tank.drain(BOTTLE_VOLUME, FluidAction.SIMULATE);
        if (fluid.getAmount() != BOTTLE_VOLUME) {
            return ItemStack.EMPTY;
        }
        for (var entry : FluidHelper.BOTTLE_FILL_MAP.entrySet()) {
            if (entry.getKey().test(fluid)) {
                var result = entry.getValue().apply(fluid);
                if (!result.isEmpty()) {
                    tank.drain(fluid, FluidAction.EXECUTE);
                }
                return result;
            }
        }
        return ItemStack.EMPTY;
    }
}
