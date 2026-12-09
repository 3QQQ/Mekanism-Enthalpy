package dev.mekenthalpy.machine;

import java.util.Arrays;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.capabilities.holder.fluid.FluidTankHelper;
import mekanism.common.capabilities.holder.fluid.IFluidTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.capabilities.holder.slot.InventorySlotHelper;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.TileComponentEjector;
import mekanism.common.tile.component.config.DataType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

public final class NullifierTile extends FilteredDeviceTile {
    private static final int STAGING_CAPACITY = 8_000;
    private IExtendedFluidTank stagedFluid;
    private InputInventorySlot stagedItem;

    NullifierTile(BlockPos pos, BlockState state) {
        super(pos, state);
        configComponent.setupInputConfig(TransmissionType.ITEM, stagedItem).setDataType(DataType.INPUT, RelativeSide.FRONT);
        configComponent.setupInputConfig(TransmissionType.FLUID, stagedFluid).setDataType(DataType.INPUT, RelativeSide.FRONT);
        ejectorComponent = new TileComponentEjector(this);
    }

    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        var holder = InventorySlotHelper.forSideWithConfig(this);
        stagedItem = InputInventorySlot.at(stack -> true, listener, 55, 45);
        holder.addSlot(stagedItem);
        return holder.build();
    }

    @Override
    protected IFluidTankHolder getInitialFluidTanks(IContentsListener listener) {
        var holder = FluidTankHelper.forSideWithConfig(this);
        stagedFluid = holder.addTank(BasicFluidTank.create(STAGING_CAPACITY, listener));
        return holder.build();
    }

    public IExtendedFluidTank stagedFluid() {
        return stagedFluid;
    }

    public boolean hasStaging() {
        return !stagedItem.isEmpty() || !stagedFluid.isEmpty();
    }

    public void deleteStaging() {
        if (getLevel() != null && !getLevel().isClientSide()) {
            stagedItem.setStack(ItemStack.EMPTY);
            stagedFluid.setStack(FluidStack.EMPTY);
        }
    }

    @Override
    public boolean hasFluidFilters() {
        return true;
    }

    @Override
    protected boolean onUpdateServer() {
        boolean update = super.onUpdateServer();
        setActive(canFunction());
        return update;
    }

    private boolean connected(TransmissionType type, Direction side) {
        var config = configComponent.getConfig(type);
        return side == null ? Arrays.stream(RelativeSide.values()).anyMatch(face -> config.getDataType(face) == DataType.INPUT)
                : config.getDataType(RelativeSide.fromDirections(getDirection(), side)) == DataType.INPUT;
    }

    private boolean automatic(TransmissionType type, Direction side) {
        return getLevel() != null && !getLevel().isClientSide() && !isRemoved() && connected(type, side) && canFunction();
    }

    IItemHandler itemPort(Direction side) {
        if (!connected(TransmissionType.ITEM, side)) {
            return null;
        }
        return new IItemHandler() {
            @Override
            public int getSlots() {
                return 1;
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return ItemStack.EMPTY;
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                return isItemValid(slot, stack) ? ItemStack.EMPTY : stack;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return ItemStack.EMPTY;
            }

            @Override
            public int getSlotLimit(int slot) {
                return Item.ABSOLUTE_MAX_STACK_SIZE;
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                return slot == 0 && automatic(TransmissionType.ITEM, side) && accepts(stack);
            }
        };
    }

    IFluidHandler fluidPort(Direction side) {
        if (!connected(TransmissionType.FLUID, side)) {
            return null;
        }
        return new SingleTankPort() {
            @Override
            public FluidStack getFluidInTank(int tank) {
                return FluidStack.EMPTY;
            }

            @Override
            public int getTankCapacity(int tank) {
                return Integer.MAX_VALUE;
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return tank == 0 && automatic(TransmissionType.FLUID, side) && accepts(stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                return isFluidValid(0, resource) ? resource.getAmount() : 0;
            }

            @Override
            public FluidStack drain(int amount, FluidAction action) {
                return FluidStack.EMPTY;
            }
        };
    }

    public IFluidHandler stagingPort() {
        return new SingleTankPort() {
            @Override
            public FluidStack getFluidInTank(int tank) {
                return stagedFluid.getFluid().copy();
            }

            @Override
            public int getTankCapacity(int tank) {
                return stagedFluid.getCapacity();
            }

            @Override
            public boolean isFluidValid(int tank, FluidStack stack) {
                return tank == 0 && stagedFluid.isFluidValid(stack);
            }

            @Override
            public int fill(FluidStack resource, FluidAction action) {
                var remainder = stagedFluid.insert(resource, action.execute() ? Action.EXECUTE : Action.SIMULATE, AutomationType.MANUAL);
                return resource.getAmount() - remainder.getAmount();
            }

            @Override
            public FluidStack drain(int amount, FluidAction action) {
                return stagedFluid.extract(amount, action.execute() ? Action.EXECUTE : Action.SIMULATE, AutomationType.MANUAL);
            }
        };
    }

    private abstract static class SingleTankPort implements IFluidHandler {
        @Override
        public final int getTanks() {
            return 1;
        }

        @Override
        public final FluidStack drain(FluidStack stack, FluidAction action) {
            return FluidStack.isSameFluidSameComponents(stack, getFluidInTank(0))
                    ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }
    }
}
