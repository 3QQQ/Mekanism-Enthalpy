package dev.mekenthalpy.machine;

import dev.mekenthalpy.fluid.PotionFluid;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.inventory.container.slot.SlotOverlay;
import mekanism.common.inventory.slot.FluidInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/** Mekanism container slot with local support for vanilla bottles, which have no fluid capability. */
final class BrewingContainerSlot extends FluidInventorySlot {
    private final boolean inlet;

    BrewingContainerSlot(IExtendedFluidTank tank, boolean inlet, IContentsListener listener, int x, int y) {
        super(tank, ConstantPredicates.alwaysFalse(), stack -> accepts(tank, inlet, stack), listener, x, y);
        this.inlet = inlet;
        setSlotOverlay(inlet ? SlotOverlay.PLUS : SlotOverlay.MINUS);
    }

    private static boolean accepts(IExtendedFluidTank tank, boolean inlet, ItemStack stack) {
        if (inlet) {
            if (stack.is(Items.POTION)) {
                var fluid = PotionFluid.bottledFluid(stack);
                return !fluid.isEmpty() && tank.isFluidValid(fluid);
            }
            return getFillPredicate(tank).test(stack);
        }
        if (stack.is(Items.GLASS_BOTTLE)) {
            return true;
        }
        var handler = tryGetFluidHandlerUnstacked(stack);
        return handler != null && (tank.isEmpty() ? isNonFullFluidContainer(handler)
                : handler.fill(tank.getFluid().copy(), FluidAction.SIMULATE) > 0);
    }

    void transfer(OutputInventorySlot result) {
        if (isEmpty()) {
            return;
        }
        if (inlet) {
            if (getStack().is(Items.POTION)) {
                var fluid = PotionFluid.bottledFluid(getStack());
                if (!fluid.isEmpty() && fluidTank.insert(fluid, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()
                        && moveBottle(result, new ItemStack(Items.GLASS_BOTTLE))) {
                    fluidTank.insert(fluid, Action.EXECUTE, AutomationType.INTERNAL);
                }
            } else {
                fillTank(result);
            }
        } else if (getStack().is(Items.GLASS_BOTTLE)) {
            var fluid = fluidTank.extract(PotionFluid.BOTTLE, Action.SIMULATE, AutomationType.INTERNAL);
            var bottle = PotionFluid.fillBottle(fluid);
            if (!bottle.isEmpty() && moveBottle(result, bottle)) {
                fluidTank.extract(PotionFluid.BOTTLE, Action.EXECUTE, AutomationType.INTERNAL);
            }
        } else {
            drainTank(result);
        }
    }

    private boolean moveBottle(OutputInventorySlot result, ItemStack bottle) {
        if (!result.insertItem(bottle, Action.SIMULATE, AutomationType.INTERNAL).isEmpty()) {
            return false;
        }
        result.insertItem(bottle, Action.EXECUTE, AutomationType.INTERNAL);
        shrinkStack(1, Action.EXECUTE);
        return true;
    }
}
