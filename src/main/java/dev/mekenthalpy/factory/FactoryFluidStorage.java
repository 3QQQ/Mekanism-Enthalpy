package dev.mekenthalpy.factory;

import dev.mekenthalpy.factory.RedstoneFactoryBlock.Process;
import dev.mekenthalpy.factory.RedstoneFactoryBlock.Variant;
import dev.mekenthalpy.integration.thermal.RedstoneFactoryThermal;
import dev.mekenthalpy.integration.thermal.ThermalBottleTransfer;
import dev.mekenthalpy.integration.thermal.ThermalEndpoints;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

public final class FactoryFluidStorage {

    private final RedstoneFactoryTile tile;
    private final List<FluidTank> tanks;
    private final int outputStart;
    private final ItemStackHandler containers;

    private ItemStackHandler createContainerSlots(int count) {
        return new ItemStackHandler(count) {
            @Override public int getSlotLimit(int slot) { return 1; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return acceptsContainer(tile.variant(), stack); }
            @Override protected void onContentsChanged(int slot) { tile.setChanged(); }
        };
    }

    private final IFluidHandler input;
    private final IFluidHandler output;
    private final IFluidHandler both;

    FactoryFluidStorage(RedstoneFactoryTile tile) {
        this.tile = tile;
        var variant = tile.variant();
        outputStart = variant.outputTankStart();
        tanks = new ArrayList<>(variant.tankCount());
        for (int tank = 0; tank < variant.tankCount(); tank++) {
            tanks.add(createTank(tank));
        }
        containers = createContainerSlots(tanks.size());
        input = new Ports(true, false);
        output = new Ports(false, true);
        both = new Ports(true, true);
    }

    private FluidTank createTank(int role) {
        return new FluidTank(capacity(role, 1), fluid -> role >= outputStart
                || ThermalEndpoints.available() && RedstoneFactoryThermal.validFluidInput(tile.variant(), fluid)) {
            @Override
            protected void onContentsChanged() {
                if (role < outputStart) {
                    tile.factoryInputsChanged();
                } else {
                    tile.setChanged();
                }
            }
        };
    }

    private int capacity(int role, double modifier) {
        int base = tile.variant().tankCapacity(role);
        return (int) Math.min(Integer.MAX_VALUE, base * tile.variant().lines() * modifier);
    }

    boolean fits(double modifier) {
        for (int role = 0; role < tanks.size(); role++) {
            if (tanks.get(role).getFluidAmount() > capacity(role, modifier)) {
                return false;
            }
        }
        return true;
    }

    void resize(double modifier) {
        for (int role = 0; role < tanks.size(); role++) {
            tanks.get(role).setCapacity(capacity(role, modifier));
        }
    }

    public static boolean acceptsContainer(Variant variant, ItemStack stack) {
        return FluidUtil.getFluidHandler(stack).isPresent() || bottlesAvailable(variant) && ThermalBottleTransfer.accepts(stack);
    }

    public static FluidStack containedFluid(Variant variant, ItemStack stack) {
        var contained = FluidUtil.getFluidContained(stack).orElse(FluidStack.EMPTY);
        return contained.isEmpty() && bottlesAvailable(variant) ? ThermalBottleTransfer.contained(stack) : contained;
    }

    private static boolean bottlesAvailable(Variant variant) {
        return variant.process() == Process.BREWING && ThermalEndpoints.available();
    }

    public ItemStackHandler containers() { return containers; }
    IFluidHandler inputPort() { return input; }
    IFluidHandler outputPort() { return output; }

    IFluidHandler combinedPort() { return both; }

    void pushOutputs(IFluidHandler target, int amount) {
        for (int tank = outputStart; tank < tanks.size(); tank++) {
            FluidUtil.tryFluidTransfer(target, tanks.get(tank), amount, true);
        }
    }

    FluidStack suppliedInput() {
        return outputStart == 0 ? FluidStack.EMPTY : tanks.get(0).getFluid();
    }

    FluidStack inputForNewBatch() {
        FluidStack stack = suppliedInput();
        long free = (long) stack.getAmount() - tile.reservedFluidInput();
        return free <= 0 ? FluidStack.EMPTY : new FluidStack(stack, (int) free);
    }

    List<FluidStack> prepareOutputs(List<FluidStack> products) {
        var proposed = new ArrayList<FluidStack>(tanks.size() - outputStart);
        for (int i = outputStart; i < tanks.size(); i++) {
            proposed.add(tanks.get(i).getFluid().copy());
        }
        for (FluidStack product : products) {
            int left = placeFluid(proposed, product, product.getAmount(), false);
            if (placeFluid(proposed, product, left, true) > 0) {
                return null;
            }
        }
        return proposed;
    }

    private int placeFluid(List<FluidStack> proposed, FluidStack product, int left, boolean emptyTanks) {
        for (int i = 0; i < proposed.size() && left > 0; i++) {
            FluidStack present = proposed.get(i);
            if (emptyTanks ? !present.isEmpty() : present.isEmpty() || !present.isFluidEqual(product)) {
                continue;
            }
            int moved = Math.min(left, tanks.get(i + outputStart).getCapacity() - present.getAmount());
            if (moved > 0) {
                proposed.set(i, new FluidStack(product, present.getAmount() + moved));
                left -= moved;
            }
        }
        return left;
    }

    void finish(ThermalFactoryPlan.FluidBatch batch, List<FluidStack> proposed) {
        if (!batch.input().isEmpty()) {
            tanks.get(0).drain(batch.input(), IFluidHandler.FluidAction.EXECUTE);
        }
        for (int i = 0; i < proposed.size(); i++) {
            tanks.get(i + outputStart).setFluid(proposed.get(i));
        }
    }

    void exchangeContainers() {
        for (int role = 0; role < tanks.size(); role++) {
            ItemStack stack = containers.getStackInSlot(role);
            if (stack.isEmpty()) {
                continue;
            }
            var result = role < outputStart
                    ? FluidUtil.tryEmptyContainer(stack, input, Integer.MAX_VALUE, null, true)
                    : FluidUtil.tryFillContainer(stack, tanks.get(role), Integer.MAX_VALUE, null, true);
            if (result.isSuccess()) {
                containers.setStackInSlot(role, result.getResult());
            } else if (bottlesAvailable(tile.variant())) {
                var bottled = role < outputStart ? ThermalBottleTransfer.empty(stack, input)
                        : ThermalBottleTransfer.fill(stack, tanks.get(role));
                if (!bottled.isEmpty()) {
                    containers.setStackInSlot(role, bottled);
                }
            }
        }
    }

    public List<TankContents> contents() {
        return tanks.stream().map(tank -> new TankContents(tank.getFluid().copy(), tank.getCapacity())).toList();
    }

    void receiveOriginal(List<FluidStack> fluids) {
        for (int tank = 0; tank < tanks.size(); tank++) {
            tanks.get(tank).setFluid(fluids.get(tank).copy());
        }
        tile.factoryInputsChanged();
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        for (int tank = 0; tank < tanks.size(); tank++) {
            tag.put("tank_" + tank, tanks.get(tank).writeToNBT(new CompoundTag()));
        }
        tag.put("containers", containers.serializeNBT());
        return tag;
    }

    void load(CompoundTag tag) {
        for (int tank = 0; tank < tanks.size(); tank++) {
            tanks.get(tank).readFromNBT(tag.getCompound("tank_" + tank));
        }
        if (tag.contains("containers")) {
            containers.deserializeNBT(tag.getCompound("containers"));
        }
    }

    public record TankContents(FluidStack fluid, int capacity) {
        public boolean matches(TankContents other) {
            return capacity == other.capacity && fluid.getAmount() == other.fluid.getAmount() && fluid.isFluidEqual(other.fluid);
        }
    }

    private final class Ports implements IFluidHandler {
        private final boolean fill;
        private final boolean drain;
        private final int offset;

        private Ports(boolean fill, boolean drain) {
            this.fill = fill && outputStart > 0;
            this.drain = drain;
            offset = this.fill ? 0 : outputStart;
        }

        @Override public int getTanks() { return (fill ? 1 : 0) + (drain ? tanks.size() - outputStart : 0); }
        @Override public FluidStack getFluidInTank(int tank) { return tanks.get(tank + offset).getFluid().copy(); }
        @Override public int getTankCapacity(int tank) { return tanks.get(tank + offset).getCapacity(); }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return fill && tank == 0 && tile.admitsFluid(stack) && tanks.get(0).isFluidValid(stack); }
        @Override public int fill(FluidStack resource, FluidAction action) { return fill && tile.admitsFluid(resource) ? tanks.get(0).fill(resource, action) : 0; }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!drain || resource.isEmpty()) {
                return FluidStack.EMPTY;
            }
            for (int tank = outputStart; tank < tanks.size(); tank++) {
                var extracted = tanks.get(tank).drain(resource, action);
                if (!extracted.isEmpty()) {
                    return extracted;
                }
            }
            return FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int amount, FluidAction action) {
            if (!drain || amount <= 0) {
                return FluidStack.EMPTY;
            }
            for (int tank = outputStart; tank < tanks.size(); tank++) {
                var extracted = tanks.get(tank).drain(amount, action);
                if (!extracted.isEmpty()) {
                    return extracted;
                }
            }
            return FluidStack.EMPTY;
        }
    }
}
