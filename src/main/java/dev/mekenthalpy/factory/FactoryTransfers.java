package dev.mekenthalpy.factory;

import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

final class FactoryTransfers {
    private FactoryTransfers() {
    }

    static void tick(RedstoneFactoryTile tile, Level level, Direction facing, IItemHandler input, IItemHandler output) {
        FactoryControls control = tile.controls();
        if (control.transfer() == 0 || (level.getGameTime() + tile.getBlockPos().asLong()) % 20 != 0) {
            return;
        }
        // Bound each trip to a normal item stack independently of the shared stock's capacity.
        int amount = Math.min(64, 4 * tile.variant().lines());
        for (Direction side : Direction.values()) {
            int mode = control.side(FactoryControls.relativeSide(side, facing));
            boolean pull = (control.transfer() & 1) != 0 && FactoryControls.input(mode);
            boolean push = (control.transfer() & 2) != 0 && FactoryControls.output(mode);
            if (!pull && !push) {
                continue;
            }
            var pos = tile.getBlockPos().relative(side);
            var adjacent = level.hasChunkAt(pos) ? level.getBlockEntity(pos) : null;
            if (adjacent == null) {
                continue;
            }
            var handler = adjacent.getCapability(ForgeCapabilities.ITEM_HANDLER, side.getOpposite()).orElse(null);
            if (handler != null) {
                if (pull && input != null) {
                    move(tile, handler, input, amount);
                }
                if (push && output != null) {
                    move(tile, output, handler, amount);
                }
            }
            var storage = tile.fluidStorage();
            if (storage != null) {
                var fluid = adjacent.getCapability(ForgeCapabilities.FLUID_HANDLER, side.getOpposite()).orElse(null);
                if (fluid != null) {
                    if (pull && tile.variant().hasFluidInput()) {
                        FluidUtil.tryFluidTransfer(storage.inputPort(), fluid, 1000, true);
                    }
                    if (push) {
                        storage.pushOutputs(fluid, 1000);
                    }
                }
            }
        }
    }

    private static void move(RedstoneFactoryTile tile, IItemHandler source, IItemHandler target, int limit) {
        int remaining = limit;
        for (int slot = 0; slot < source.getSlots() && remaining > 0; slot++) {
            var sample = source.extractItem(slot, remaining, true);
            if (sample.isEmpty()) {
                continue;
            }
            int accepted = sample.getCount() - ItemHandlerHelper.insertItemStacked(target, sample.copy(), true).getCount();
            if (accepted == 0) {
                continue;
            }
            ItemStack extracted = source.extractItem(slot, accepted, false);
            ItemStack left = ItemHandlerHelper.insertItemStacked(target, extracted, false);
            remaining -= extracted.getCount() - left.getCount();
            if (!left.isEmpty()) {
                left = source.insertItem(slot, left, false);
                if (!left.isEmpty()) {
                    var pos = tile.getBlockPos();
                    Containers.dropItemStack(tile.getLevel(), pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, left);
                }
            }
        }
    }
}
