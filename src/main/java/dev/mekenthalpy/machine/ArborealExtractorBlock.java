package dev.mekenthalpy.machine;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ArborealExtractorBlock extends BaseEntityBlock {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TILES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Enthalpy.MOD_ID);
    private static final MapCodec<ArborealExtractorBlock> CODEC = simpleCodec(ArborealExtractorBlock::new);

    public static final DeferredBlock<ArborealExtractorBlock> BLOCK = BLOCKS.register("arboreal_extractor",
            () -> new ArborealExtractorBlock(BlockBehaviour.Properties.of().strength(3, 6).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops()));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ArborealExtractorTile>> TILE =
            TILES.register("arboreal_extractor", () -> BlockEntityType.Builder.of(ArborealExtractorTile::new, BLOCK.get()).build(null));
    static final DeferredHolder<DataComponentType<?>, DataComponentType<SimpleFluidContent>> CARRIED_SAP =
            COMPONENTS.registerComponentType("carried_sap", builder ->
                    builder.persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC));

    static {
        ITEMS.registerSimpleBlockItem(BLOCK);
    }

    ArborealExtractorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false));
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
        COMPONENTS.register(bus);
        bus.addListener(ArborealExtractorBlock::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, TILE.get(), (tile, side) -> tile.tank());
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TILE.get(), (tile, side) -> tile.fertilizer());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT);
    }

    @Override
    protected MapCodec<ArborealExtractorBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArborealExtractorTile(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        return world.isClientSide ? null : createTickerHelper(type, TILE.get(), ArborealExtractorTile::tick);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level world, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(world.getBlockEntity(pos) instanceof ArborealExtractorTile tile)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (held.is(ArborealExtractorTile.FERTILIZER)) {
            var remainder = tile.fertilizer().insertItem(0, held, world.isClientSide);
            if (remainder.getCount() == held.getCount()) {
                return ItemInteractionResult.FAIL;
            }
            if (!world.isClientSide && !player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, remainder);
            }
            return ItemInteractionResult.sidedSuccess(world.isClientSide);
        }
        if (FluidUtil.getFluidHandler(held).isPresent()) {
            if (!world.isClientSide && !FluidUtil.interactWithFluidHandler(player, hand, tile.tank())) {
                return ItemInteractionResult.FAIL;
            }
            return ItemInteractionResult.sidedSuccess(world.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof ArborealExtractorTile tile) {
            player.displayClientMessage(Component.translatable("message.mekenthalpy.arboreal_contents",
                    tile.tank().getFluid().getHoverName(), tile.tank().getFluidAmount()), true);
        }
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
