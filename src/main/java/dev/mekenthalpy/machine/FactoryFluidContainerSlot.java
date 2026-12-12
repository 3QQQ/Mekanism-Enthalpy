package dev.mekenthalpy.machine;

import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.SerializationConstants;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.functions.ConstantPredicates;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.capabilities.fluid.DynamicFluidHandler;
import mekanism.common.inventory.container.slot.ContainerSlotType;
import mekanism.common.inventory.container.slot.SlotOverlay;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Empties or fills one container in place at a factory's shared fluid port. */
final class FactoryFluidContainerSlot extends BasicInventorySlot {
    private final IFluidHandler port;
    private final boolean inlet;

    FactoryFluidContainerSlot(IExtendedFluidTank tank, boolean inlet, IContentsListener listener, int x, int y) {
        super(1, ConstantPredicates.alwaysTrueBi(), ConstantPredicates.alwaysTrueBi(),
                item -> FluidUtil.getFluidHandler(item.copyWithCount(1)).isPresent(), listener, x, y);
        this.inlet = inlet;
        var tanks = List.of(tank);
        port = new DynamicFluidHandler(side -> tanks, side -> !inlet, side -> inlet, null);
        setSlotType(inlet ? ContainerSlotType.INPUT : ContainerSlotType.OUTPUT);
        setSlotOverlay(inlet ? SlotOverlay.PLUS : SlotOverlay.MINUS);
    }

    void transferContainer() {
        if (getCount() != 1) {
            return;
        }
        var result = inlet ? FluidUtil.tryEmptyContainer(getStack(), port, Integer.MAX_VALUE, null, true)
                : FluidUtil.tryFillContainer(getStack(), port, Integer.MAX_VALUE, null, true);
        if (result.isSuccess()) {
            setStackUnchecked(result.getResult());
        }
    }

    static List<IInventorySlot> slotsForAttachment(List<IInventorySlot> slots, AttachedItems attached, int added) {
        int originalSize = slots.size() - added;
        return attached.containers().size() == originalSize ? slots.subList(0, originalSize) : slots;
    }

    static CompoundTag moveSavedSlot(CompoundTag snapshot, int previousIndex, int newIndex) {
        CompoundTag state = snapshot.copy();
        if (previousIndex >= 0) {
            for (Tag entry : state.getList(SerializationConstants.ITEMS, Tag.TAG_COMPOUND)) {
                var slot = (CompoundTag) entry;
                if (slot.getByte(SerializationConstants.SLOT) == previousIndex) {
                    slot.putByte(SerializationConstants.SLOT, (byte) newIndex);
                    break;
                }
            }
        }
        return state;
    }
}
