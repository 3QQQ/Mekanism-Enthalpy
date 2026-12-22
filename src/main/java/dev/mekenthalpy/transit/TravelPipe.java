package dev.mekenthalpy.transit;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.Block;

/** Passive passenger route segment. No tickers, capabilities or material-network membership. */
public final class TravelPipe extends PipeBlock {
    final boolean express;
    TravelPipe(boolean express) {
        super(0.3125F, Properties.of().strength(2, 6).noOcclusion().sound(SoundType.METAL));
        this.express = express;
        var state = defaultBlockState();
        for (var prop : PROPERTY_BY_DIRECTION.values()) state = state.setValue(prop, false);
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<TravelPipe> codec() { return MapCodec.unit(this); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        PROPERTY_BY_DIRECTION.values().forEach(p -> builder.add(p));
    }

    private boolean connects(BlockState state) {
        return state.getBlock() instanceof TravelPipe || state.is(Transit.Device.STATION.block());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state = defaultBlockState();
        for (var side : Direction.values()) {
            state = state.setValue(PROPERTY_BY_DIRECTION.get(side), connects(ctx.getLevel().getBlockState(ctx.getClickedPos().relative(side))));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos neighbor) {
        return state.setValue(PROPERTY_BY_DIRECTION.get(side), connects(other));
    }
}
