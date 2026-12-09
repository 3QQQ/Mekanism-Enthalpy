package dev.mekenthalpy.rail;

import dev.mekenthalpy.rail.RailTransport.Cart;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

public final class RailDockTile extends BlockEntity {
    private final RailInventory.Battery energy = new RailInventory.Battery(this::setChanged);
    private final FluidTank tank = new FluidTank(RailTransport.FLUID_CAPACITY) {
        @Override
        protected void onContentsChanged() {
            setChanged();
        }
    };
    private int comparatorSignal;

    RailDockTile(BlockPos pos, BlockState state) {
        super(RailTransport.DOCK_TILE.get(), pos, state);
    }

    public IEnergyStorage energy() {
        return energy;
    }

    public FluidTank tank() {
        return tank;
    }

    public int comparatorSignal() {
        return comparatorSignal;
    }

    private void updateComparator(Level world, int signal) {
        if (signal != comparatorSignal) {
            comparatorSignal = signal;
            world.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    static void tick(Level level, BlockPos pos, BlockState state, RailDockTile dock) {
        var track = pos.above();
        if (!level.getBlockState(track).is(BlockTags.RAILS)) {
            dock.updateComparator(level, 0);
            return;
        }
        var carts = level.getEntitiesOfClass(RailMinecart.class, new AABB(track),
                cart -> cart.isAlive() && cart.kind() != Cart.UNDERWATER && cart.blockPosition().equals(track)
                        && cart.getDeltaMovement().horizontalDistanceSqr() < 0.0016);
        if (carts.size() != 1) {
            dock.updateComparator(level, 0);
            return;
        }
        var cart = carts.getFirst();
        boolean unload = RailDockBlock.isUnloading(state, level, pos);
        if (cart.kind() == Cart.ENERGY) {
            RailInventory.moveEnergy(unload ? cart.energy() : dock.energy(), unload ? dock.energy() : cart.energy(), RailTransport.ENERGY_RATE);
            dock.updateComparator(level, 1 + Math.min(14, 14 * cart.energy().getEnergyStored() / cart.energy().getMaxEnergyStored()));
        } else {
            FluidUtil.tryFluidTransfer(unload ? dock.tank() : cart.tank(), unload ? cart.tank() : dock.tank(), RailTransport.FLUID_RATE, true);
            dock.updateComparator(level, 1 + Math.min(14, 14 * cart.tank().getFluidAmount() / cart.tank().getCapacity()));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("rail_energy", energy.getEnergyStored());
        tank.writeToNBT(registries, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.load(tag.getInt("rail_energy"));
        tank.readFromNBT(registries, tag);
        RailInventory.setFluid(tank, tank.getFluid());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (energy.getEnergyStored() > 0) {
            builder.set(RailTransport.ENERGY.get(), energy.getEnergyStored());
        }
        if (!tank.isEmpty()) {
            builder.set(RailTransport.FLUID.get(), SimpleFluidContent.copyOf(tank.getFluid()));
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        energy.load(input.getOrDefault(RailTransport.ENERGY.get(), 0));
        RailInventory.setFluid(tank, input.getOrDefault(RailTransport.FLUID.get(), SimpleFluidContent.EMPTY).copy());
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("rail_energy");
        tag.remove("Fluid");
    }
}
