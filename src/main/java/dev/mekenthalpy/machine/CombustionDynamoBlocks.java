package dev.mekenthalpy.machine;

import dev.mekenthalpy.Enthalpy;
import dev.mekenthalpy.recipe.DynamoFuelRecipe;
import dev.mekenthalpy.recipe.FluidDynamoFuelRecipe.Kind;
import mekanism.common.block.attribute.AttributeEnergy;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeSideConfig;
import mekanism.common.block.attribute.AttributeStateFacing;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.registration.impl.BlockDeferredRegister;
import mekanism.common.registration.impl.BlockRegistryObject;
import mekanism.common.registration.impl.ContainerTypeDeferredRegister;
import mekanism.common.registration.impl.ContainerTypeRegistryObject;
import mekanism.common.registration.impl.TileEntityTypeDeferredRegister;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.util.VoxelShapeUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;

public final class CombustionDynamoBlocks {
    private static final String ID = "combustion_dynamo";
    private static final BlockDeferredRegister BLOCKS = new BlockDeferredRegister(Enthalpy.MOD_ID);
    private static final TileEntityTypeDeferredRegister TILES = new TileEntityTypeDeferredRegister(Enthalpy.MOD_ID);
    private static final ContainerTypeDeferredRegister MENUS = new ContainerTypeDeferredRegister(Enthalpy.MOD_ID);
    public static final ContainerTypeRegistryObject<MekanismTileContainer<CombustionDynamoTile>> MENU =
            MENUS.register(ID, CombustionDynamoTile.class);
    public static final BlockRegistryObject<DynamoBlock, BlockItem> BLOCK = Variant.SOLID.block;

    private CombustionDynamoBlocks() {
    }

    private static DynamoBlock createBlock(Variant variant) {
        var type = new Machine<>(() -> variant.tile, () -> "description.mekenthalpy." + variant.id);
        type.add(variant == Variant.REACTANT
                        ? AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID, TransmissionType.HEAT)
                        : variant.supportsSteam()
                ? AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID, TransmissionType.CHEMICAL)
                : variant.fluidKind == null
                        ? AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY)
                        : AttributeSideConfig.create(TransmissionType.ITEM, TransmissionType.ENERGY, TransmissionType.FLUID),
                new AttributeGui(() -> MENU, null), new AttributeEnergy(() -> 0L, () -> CombustionDynamoTile.CAPACITY),
                new AttributeStateFacing(BlockStateProperties.FACING));
        return new DynamoBlock(type, variant);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        TILES.register(bus);
        MENUS.register(bus);
    }

    public enum Variant {
        SOLID(ID, DynamoFuelRecipe.Kind.COMBUSTION, null),
        LAVA("lava_dynamo", null, Kind.LAVA),
        LIQUID("liquid_fuel_dynamo", null, Kind.LIQUID),
        FOOD("food_dynamo", DynamoFuelRecipe.Kind.FOOD, null),
        GEM("gem_dynamo", DynamoFuelRecipe.Kind.GEM, null),
        COIN("coin_dynamo", DynamoFuelRecipe.Kind.COIN, null),
        ENCHANTED("disenchantment_dynamo", DynamoFuelRecipe.Kind.ENCHANTED, null),
        REACTANT("reactant_dynamo", null, null),
        STEAM("steam_dynamo", DynamoFuelRecipe.Kind.COMBUSTION, null);

        public boolean supportsSteam() {
            return this == STEAM || this == SOLID || this == FOOD;
        }

        private final String id;
        private final DynamoFuelRecipe.Kind itemKind;
        private final Kind fluidKind;
        private final BlockRegistryObject<DynamoBlock, BlockItem> block;
        private final TileEntityTypeRegistryObject<CombustionDynamoTile> tile;

        Variant(String id, DynamoFuelRecipe.Kind itemKind, Kind fluidKind) {
            this.id = id;
            this.itemKind = itemKind;
            this.fluidKind = fluidKind;
            block = BLOCKS.register(id, () -> createBlock(this));
            tile = TILES.mekBuilder(block, CombustionDynamoTile::new)
                    .clientTicker(TileEntityMekanism::tickClient)
                    .serverTicker(TileEntityMekanism::tickServer)
                    .withSimple(Capabilities.CONFIG_CARD)
                    .build();
        }

        public DynamoBlock block() {
            return block.get();
        }

        public Kind fluidKind() {
            return fluidKind;
        }

        public DynamoFuelRecipe.Kind itemKind() {
            return itemKind;
        }
    }

    public static final class DynamoBlock extends FluidMachineBlock<CombustionDynamoTile> implements SimpleWaterloggedBlock {
        private static final VoxelShape[] SHAPES = new VoxelShape[Direction.values().length];

        static {
            var northCoil = Shapes.or(Block.box(1, 1, 6, 15, 15, 16), Block.box(4, 4, 0, 12, 12, 6));
            VoxelShapeUtils.setShape(northCoil, SHAPES, true);
        }

        private final Variant variant;

        private DynamoBlock(Machine<CombustionDynamoTile> type, Variant variant) {
            super(type);
            this.variant = variant;
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(BlockStateProperties.WATERLOGGED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state = super.getStateForPlacement(context);
            if (state == null) {
                return null;
            }
            // Keep the old world-state meaning of facing; the coil is on the machine's back.
            return state.setValue(BlockStateProperties.FACING, context.getNearestLookingDirection())
                    .setValue(BlockStateProperties.WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
        }

        @Override
        protected FluidState getFluidState(BlockState state) {
            return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
            if (state.getValue(BlockStateProperties.WATERLOGGED)) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return super.updateShape(state, side, neighbor, level, pos, neighborPos);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[coilSide(state).ordinal()];
        }

        @Override
        protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
            return SHAPES[coilSide(state).ordinal()];
        }

        public static Direction coilSide(BlockState state) {
            return state.getValue(BlockStateProperties.FACING).getOpposite();
        }

        public Variant variant() {
            return variant;
        }
    }
}
