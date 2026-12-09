package dev.mekenthalpy.rail;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class RailDockBlock extends BaseEntityBlock {
    public static final BooleanProperty UNLOAD = BooleanProperty.create("unload");
    private static final MapCodec<RailDockBlock> CODEC = simpleCodec(RailDockBlock::new);

    RailDockBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(UNLOAD, false));
    }

    @Override
    protected MapCodec<RailDockBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(UNLOAD);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RailDockTile(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, RailTransport.DOCK_TILE.get(), RailDockTile::tick);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RailDockTile dock ? dock.comparatorSignal() : 0;
    }

    static boolean isUnloading(BlockState state, Level level, BlockPos pos) {
        boolean unload = state.getValue(UNLOAD);
        for (Direction side : Direction.values()) {
            // The rail directly above the dock can supply its own detector signal.
            if (side != Direction.UP && level.hasSignal(pos.relative(side), side)) {
                return !unload;
            }
        }
        return unload;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide) {
            var next = state.cycle(UNLOAD);
            level.setBlock(pos, next, Block.UPDATE_CLIENTS);
            boolean unload = isUnloading(next, level, pos);
            player.displayClientMessage(Component.translatable(unload ? "message.mekenthalpy.rail.unload" : "message.mekenthalpy.rail.load"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
