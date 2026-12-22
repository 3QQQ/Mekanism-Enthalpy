package dev.mekenthalpy.machine;

import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.common.capabilities.heat.BasicHeatCapacitor;
import mekanism.common.capabilities.heat.CachedAmbientTemperature;
import mekanism.common.capabilities.holder.heat.HeatCapacitorHelper;
import mekanism.common.capabilities.holder.heat.IHeatCapacitorHolder;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.HeatSlotInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Only the reaction chamber and thermal mediator expose a configurable Mekanism heat port. */
abstract class ThermalCoupledTile extends EnthalpyConfigurableTile {
    protected BasicHeatCapacitor buffer;

    ThermalCoupledTile(Holder<Block> block, BlockPos pos, BlockState state) {
        super(block, pos, state);
        if (buffer != null) {
            var config = configComponent.getConfig(TransmissionType.HEAT);
            config.addSlotInfo(DataType.INPUT_OUTPUT, new HeatSlotInfo(true, true, List.of(buffer)));
            config.setCanEject(false);
            for (var side : RelativeSide.values()) config.setDataType(DataType.INPUT_OUTPUT, side);
        }
    }

    @Override
    protected IHeatCapacitorHolder getInitialHeatCapacitors(IContentsListener listener, CachedAmbientTemperature ambient) {
        if (getBlockHolder().value() instanceof CombustionDynamoBlocks.DynamoBlock dynamo
                && dynamo.variant() != CombustionDynamoBlocks.Variant.REACTANT) {
            return super.getInitialHeatCapacitors(listener, ambient);
        }
        var holder = HeatCapacitorHelper.forSideWithConfig(this);
        buffer = holder.addCapacitor(BasicHeatCapacitor.create(32, 4, 120, ambient, listener));
        return holder.build();
    }

    public double temperature() {
        return buffer == null ? 0 : buffer.getTemperature();
    }
}
