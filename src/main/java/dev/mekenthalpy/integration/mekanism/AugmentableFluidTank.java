package dev.mekenthalpy.integration.mekanism;

import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.Predicate;
import mekanism.api.Action;
import mekanism.api.IContentsListener;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;

public final class AugmentableFluidTank extends BasicFluidTank {
    private final TileEntityMekanism host;
    private int clientCapacity;

    private AugmentableFluidTank(TileEntityMekanism host, int base, boolean input, Predicate<FluidStack> canInsert,
                                 Predicate<FluidStack> validator, IContentsListener listener) {
        super(base, input ? ConstantPredicates.notExternal() : ConstantPredicates.alwaysTrueBi(),
                input ? (stack, automation) -> canInsert.test(stack) : ConstantPredicates.internalOnly(), validator, listener);
        this.host = host;
        clientCapacity = base;
    }

    public static AugmentableFluidTank input(TileEntityMekanism host, int base, Predicate<FluidStack> validator,
                                           IContentsListener listener) {
        return input(host, base, ConstantPredicates.alwaysTrue(), validator, listener);
    }

    public static AugmentableFluidTank input(TileEntityMekanism host, int base, Predicate<FluidStack> canInsert,
                                           Predicate<FluidStack> validator, IContentsListener listener) {
        return new AugmentableFluidTank(host, base, true, canInsert, validator, listener);
    }

    public static AugmentableFluidTank output(TileEntityMekanism host, int base, IContentsListener listener) {
        return new AugmentableFluidTank(host, base, false, ConstantPredicates.alwaysTrue(), ConstantPredicates.alwaysTrue(), listener);
    }

    @Override
    public int getCapacity() {
        if (host.getLevel() instanceof ServerLevel level && level.getServer().isSameThread() && !host.isRemoved()) {
            return MachineUpgrades.stats(host).processingFluidCapacity(super.getCapacity());
        }
        return clientCapacity;
    }

    @Override
    public int getNeeded() {
        return Math.max(0, getCapacity() - getFluidAmount());
    }

    @Override
    public int setStackSize(int amount, Action action) {
        int current = getFluidAmount();
        if (current == 0) {
            return 0;
        }
        // The authoritative client update can arrive before the new capacity. On the server, lowering capacity
        // blocks insertion but allows an overfilled tank to drain by the actual amount requested.
        boolean client = host.getLevel() != null && host.getLevel().isClientSide();
        int limit = client ? Integer.MAX_VALUE : Math.max(current, getCapacity());
        int next = Math.clamp(amount, 0, limit);
        if (action.execute() && next != current) {
            setStackUnchecked(getFluid().copyWithAmount(next));
        }
        return next;
    }

    public void trackCapacity(MekanismContainer menu) {
        menu.track(SyncableInt.create(this::getCapacity, capacity -> clientCapacity = capacity));
    }
}
