package dev.mekenthalpy.machine;

import java.util.List;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.fluid.IExtendedFluidTank;
import net.neoforged.neoforge.fluids.FluidStack;

final class BatchFluidIntake {
    private BatchFluidIntake() {
    }

    static FluidStack insert(FluidStack stack, List<Target> targets, Action action, AutomationType automation) {
        int[] accepted = new int[targets.size()];
        int[] planned = new int[targets.size()];
        int remaining = stack.getAmount();
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            IExtendedFluidTank tank = target.tank();
            accepted[i] = stack.getAmount() - tank.insert(stack, Action.SIMULATE, automation).getAmount();
            int toBatch = target.batch() - tank.getFluidAmount() % target.batch();
            planned[i] = Math.min(Math.min(accepted[i], toBatch), remaining);
            remaining -= planned[i];
        }
        for (int i = 0; i < targets.size() && remaining > 0; i++) {
            int more = Math.min(accepted[i] - planned[i], remaining);
            planned[i] += more;
            remaining -= more;
        }
        if (action.execute()) {
            for (int i = 0; i < targets.size(); i++) {
                if (planned[i] > 0) {
                    targets.get(i).tank().insert(stack.copyWithAmount(planned[i]), Action.EXECUTE, automation);
                }
            }
        }
        return stack.copyWithAmount(remaining);
    }

    record Target(IExtendedFluidTank tank, int batch) {
    }
}
