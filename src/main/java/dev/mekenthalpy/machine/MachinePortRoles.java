package dev.mekenthalpy.machine;

import java.util.ArrayList;
import java.util.List;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;

final class MachinePortRoles {
    private MachinePortRoles() {
    }

    static void items(ConfigInfo config) {
        List<IInventorySlot> inputs = itemSlots(config, DataType.INPUT, DataType.INPUT_1, DataType.INPUT_2);
        List<IInventorySlot> outputs = itemSlots(config, DataType.OUTPUT, DataType.OUTPUT_1, DataType.OUTPUT_2);
        inputOutput(config, inputs, outputs);
    }

    static void groupedItems(ConfigInfo config, List<IInventorySlot> inputs) {
        groupedItems(config, inputs, itemSlots(config, DataType.OUTPUT_1, DataType.OUTPUT_2));
    }

    static void groupedItems(ConfigInfo config, List<IInventorySlot> inputs, List<IInventorySlot> outputs) {
        config.addSlotInfo(DataType.INPUT, new InventorySlotInfo(true, false, List.copyOf(inputs)));
        config.addSlotInfo(DataType.OUTPUT, new InventorySlotInfo(false, true, List.copyOf(outputs)));
        inputOutput(config, inputs, outputs);
    }

    private static void inputOutput(ConfigInfo config, List<IInventorySlot> inputs, List<IInventorySlot> outputs) {
        if (!inputs.isEmpty() && !outputs.isEmpty()) {
            var both = new ArrayList<>(inputs);
            both.addAll(outputs);
            config.addSlotInfo(DataType.INPUT_OUTPUT, new InventorySlotInfo(true, true, both));
        }
    }

    static void fluids(ConfigInfo config) {
        if (config.getSlotInfo(DataType.INPUT) instanceof FluidSlotInfo input
                && config.getSlotInfo(DataType.OUTPUT) instanceof FluidSlotInfo output) {
            List<IExtendedFluidTank> both = new ArrayList<>(input.getTanks());
            both.addAll(output.getTanks());
            config.addSlotInfo(DataType.INPUT_OUTPUT, new FluidSlotInfo(true, true, both));
        }
    }

    private static List<IInventorySlot> itemSlots(ConfigInfo config, DataType... roles) {
        var result = new ArrayList<IInventorySlot>();
        for (var role : roles) {
            if (config.getSlotInfo(role) instanceof InventorySlotInfo info) {
                result.addAll(info.getSlots());
            }
        }
        return result;
    }
}
