package dev.mekenthalpy.factory;

import dev.mekenthalpy.Enthalpy;
import java.util.Arrays;
import mekanism.common.tier.FactoryTier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class RedstoneFactoryBlock extends BaseEntityBlock {
    public static final BooleanProperty MUFFLED = BooleanProperty.create("muffled");
    public static final String ID = "basic_redstone_factory";
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Enthalpy.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Enthalpy.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> TILES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Enthalpy.MOD_ID);
    public static final RegistryObject<RedstoneFactoryBlock> BLOCK = Variant.BASIC.block;
    public static final RegistryObject<BlockItem> ITEM = Variant.BASIC.item;
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> TILE = registerTile(ID, Process.SMELTING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> PULVERIZING_TILE = registerTile("basic_pulverizing_factory", Process.PULVERIZING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> SAWING_TILE = registerTile("basic_sawing_factory", Process.SAWING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> INDUCTION_TILE = registerTile("basic_induction_factory", Process.INDUCTION);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> REFINING_TILE = registerTile("basic_refining_factory", Process.REFINING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> BOTTLING_TILE = registerTile("basic_bottling_factory", Process.BOTTLING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> CRYSTALLIZING_TILE = registerTile("basic_crystallizing_factory", Process.CRYSTALLIZING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> MELTING_TILE = registerTile("basic_melting_factory", Process.MELTING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> CENTRIFUGING_TILE = registerTile("basic_centrifuging_factory", Process.CENTRIFUGING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> PYROLYZING_TILE = registerTile("basic_pyrolyzing_factory", Process.PYROLYZING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> CHILLING_TILE = registerTile("basic_chilling_factory", Process.CHILLING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> PRESSING_TILE = registerTile("basic_pressing_factory", Process.PRESSING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> INSOLATING_TILE = registerTile("basic_insolating_factory", Process.INSOLATING);
    public static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> BREWING_TILE = registerTile("basic_brewing_factory", Process.BREWING);
    private static final RegistryObject<BlockEntityType<RedstoneFactoryTile>> SIEVING_TILE = registerTile("wet_sieve", Process.WET_SIEVING);
    private final Variant variant;

    private RedstoneFactoryBlock(Variant variant) {
        super(Properties.of().strength(3.5F).requiresCorrectToolForDrops());
        this.variant = variant;
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.LIT, false).setValue(MUFFLED, false));
    }

    public Variant variant() {
        return variant;
    }

    private static RegistryObject<BlockEntityType<RedstoneFactoryTile>> registerTile(String id, Process process) {
        return TILES.register(id, () -> BlockEntityType.Builder.of(RedstoneFactoryTile::new,
                Arrays.stream(Variant.values()).filter(variant -> variant.process() == process).map(Variant::block).toArray(Block[]::new)).build(null));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.LIT, MUFFLED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedstoneFactoryTile(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, variant.tileType(), level.isClientSide() ? RedstoneFactoryTile::tickClient : RedstoneFactoryTile::tick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof RedstoneFactoryTile factory) {
            factory.assignOwner(player.getGameProfile());
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof RedstoneFactoryTile factory) {
            if (!factory.canAccess(player)) {
                return InteractionResult.FAIL;
            }
            NetworkHooks.openScreen(serverPlayer, factory, buffer -> {
                buffer.writeEnum(variant);
                buffer.writeEnum(factory.facing());
                var owner = factory.owner();
                buffer.writeBoolean(owner != null);
                if (owner != null) {
                    buffer.writeUUID(owner.getId());
                    buffer.writeUtf(owner.getName() == null ? "" : owner.getName(), 32);
                }
                buffer.writeByte(factory.stockAugmentSlots());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    public static void protectBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof RedstoneFactoryTile factory && !factory.canAccess(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    public enum Variant {
        BASIC(ID, FactoryTier.BASIC, 200_000, Process.SMELTING),
        ADVANCED("advanced_redstone_factory", FactoryTier.ADVANCED, 300_000, Process.SMELTING),
        ELITE("elite_redstone_factory", FactoryTier.ELITE, 400_000, Process.SMELTING),
        ULTIMATE("ultimate_redstone_factory", FactoryTier.ULTIMATE, 500_000, Process.SMELTING),
        BASIC_PULVERIZING("basic_pulverizing_factory", FactoryTier.BASIC, 200_000, Process.PULVERIZING),
        ADVANCED_PULVERIZING("advanced_pulverizing_factory", FactoryTier.ADVANCED, 300_000, Process.PULVERIZING),
        ELITE_PULVERIZING("elite_pulverizing_factory", FactoryTier.ELITE, 400_000, Process.PULVERIZING),
        ULTIMATE_PULVERIZING("ultimate_pulverizing_factory", FactoryTier.ULTIMATE, 500_000, Process.PULVERIZING),
        BASIC_SAWING("basic_sawing_factory", FactoryTier.BASIC, 200_000, Process.SAWING),
        ADVANCED_SAWING("advanced_sawing_factory", FactoryTier.ADVANCED, 300_000, Process.SAWING),
        ELITE_SAWING("elite_sawing_factory", FactoryTier.ELITE, 400_000, Process.SAWING),
        ULTIMATE_SAWING("ultimate_sawing_factory", FactoryTier.ULTIMATE, 500_000, Process.SAWING),
        BASIC_INDUCTION("basic_induction_factory", FactoryTier.BASIC, 200_000, Process.INDUCTION),
        ADVANCED_INDUCTION("advanced_induction_factory", FactoryTier.ADVANCED, 300_000, Process.INDUCTION),
        ELITE_INDUCTION("elite_induction_factory", FactoryTier.ELITE, 400_000, Process.INDUCTION),
        ULTIMATE_INDUCTION("ultimate_induction_factory", FactoryTier.ULTIMATE, 500_000, Process.INDUCTION),
        BASIC_REFINING("basic_refining_factory", FactoryTier.BASIC, 200_000, Process.REFINING),
        ADVANCED_REFINING("advanced_refining_factory", FactoryTier.ADVANCED, 300_000, Process.REFINING),
        ELITE_REFINING("elite_refining_factory", FactoryTier.ELITE, 400_000, Process.REFINING),
        ULTIMATE_REFINING("ultimate_refining_factory", FactoryTier.ULTIMATE, 500_000, Process.REFINING),
        BASIC_BOTTLING("basic_bottling_factory", FactoryTier.BASIC, 200_000, Process.BOTTLING),
        ADVANCED_BOTTLING("advanced_bottling_factory", FactoryTier.ADVANCED, 300_000, Process.BOTTLING),
        ELITE_BOTTLING("elite_bottling_factory", FactoryTier.ELITE, 400_000, Process.BOTTLING),
        ULTIMATE_BOTTLING("ultimate_bottling_factory", FactoryTier.ULTIMATE, 500_000, Process.BOTTLING),
        BASIC_CRYSTALLIZING("basic_crystallizing_factory", FactoryTier.BASIC, 200_000, Process.CRYSTALLIZING),
        ADVANCED_CRYSTALLIZING("advanced_crystallizing_factory", FactoryTier.ADVANCED, 300_000, Process.CRYSTALLIZING),
        ELITE_CRYSTALLIZING("elite_crystallizing_factory", FactoryTier.ELITE, 400_000, Process.CRYSTALLIZING),
        ULTIMATE_CRYSTALLIZING("ultimate_crystallizing_factory", FactoryTier.ULTIMATE, 500_000, Process.CRYSTALLIZING),
        BASIC_MELTING("basic_melting_factory", FactoryTier.BASIC, 200_000, Process.MELTING),
        ADVANCED_MELTING("advanced_melting_factory", FactoryTier.ADVANCED, 300_000, Process.MELTING),
        ELITE_MELTING("elite_melting_factory", FactoryTier.ELITE, 400_000, Process.MELTING),
        ULTIMATE_MELTING("ultimate_melting_factory", FactoryTier.ULTIMATE, 500_000, Process.MELTING),
        BASIC_CENTRIFUGING("basic_centrifuging_factory", FactoryTier.BASIC, 200_000, Process.CENTRIFUGING),
        ADVANCED_CENTRIFUGING("advanced_centrifuging_factory", FactoryTier.ADVANCED, 300_000, Process.CENTRIFUGING),
        ELITE_CENTRIFUGING("elite_centrifuging_factory", FactoryTier.ELITE, 400_000, Process.CENTRIFUGING),
        ULTIMATE_CENTRIFUGING("ultimate_centrifuging_factory", FactoryTier.ULTIMATE, 500_000, Process.CENTRIFUGING),
        BASIC_PYROLYZING("basic_pyrolyzing_factory", FactoryTier.BASIC, 200_000, Process.PYROLYZING),
        ADVANCED_PYROLYZING("advanced_pyrolyzing_factory", FactoryTier.ADVANCED, 300_000, Process.PYROLYZING),
        ELITE_PYROLYZING("elite_pyrolyzing_factory", FactoryTier.ELITE, 400_000, Process.PYROLYZING),
        ULTIMATE_PYROLYZING("ultimate_pyrolyzing_factory", FactoryTier.ULTIMATE, 500_000, Process.PYROLYZING),
        BASIC_CHILLING("basic_chilling_factory", FactoryTier.BASIC, 200_000, Process.CHILLING),
        ADVANCED_CHILLING("advanced_chilling_factory", FactoryTier.ADVANCED, 300_000, Process.CHILLING),
        ELITE_CHILLING("elite_chilling_factory", FactoryTier.ELITE, 400_000, Process.CHILLING),
        ULTIMATE_CHILLING("ultimate_chilling_factory", FactoryTier.ULTIMATE, 500_000, Process.CHILLING),
        BASIC_PRESSING("basic_pressing_factory", FactoryTier.BASIC, 200_000, Process.PRESSING),
        ADVANCED_PRESSING("advanced_pressing_factory", FactoryTier.ADVANCED, 300_000, Process.PRESSING),
        ELITE_PRESSING("elite_pressing_factory", FactoryTier.ELITE, 400_000, Process.PRESSING),
        ULTIMATE_PRESSING("ultimate_pressing_factory", FactoryTier.ULTIMATE, 500_000, Process.PRESSING),
        BASIC_INSOLATING("basic_insolating_factory", FactoryTier.BASIC, 200_000, Process.INSOLATING),
        ADVANCED_INSOLATING("advanced_insolating_factory", FactoryTier.ADVANCED, 300_000, Process.INSOLATING),
        ELITE_INSOLATING("elite_insolating_factory", FactoryTier.ELITE, 400_000, Process.INSOLATING),
        ULTIMATE_INSOLATING("ultimate_insolating_factory", FactoryTier.ULTIMATE, 500_000, Process.INSOLATING),
        BASIC_BREWING("basic_brewing_factory", FactoryTier.BASIC, 200_000, Process.BREWING),
        ADVANCED_BREWING("advanced_brewing_factory", FactoryTier.ADVANCED, 300_000, Process.BREWING),
        ELITE_BREWING("elite_brewing_factory", FactoryTier.ELITE, 400_000, Process.BREWING),
        ULTIMATE_BREWING("ultimate_brewing_factory", FactoryTier.ULTIMATE, 500_000, Process.BREWING),
        WET_SIEVE("wet_sieve", null, 100_000, Process.WET_SIEVING),
        BASIC_SIEVING("basic_wet_sieving_factory", FactoryTier.BASIC, 200_000, Process.WET_SIEVING),
        ADVANCED_SIEVING("advanced_wet_sieving_factory", FactoryTier.ADVANCED, 300_000, Process.WET_SIEVING),
        ELITE_SIEVING("elite_wet_sieving_factory", FactoryTier.ELITE, 400_000, Process.WET_SIEVING),
        ULTIMATE_SIEVING("ultimate_wet_sieving_factory", FactoryTier.ULTIMATE, 500_000, Process.WET_SIEVING);

        private final FactoryTier tier;
        private final int capacity;
        private final Process process;
        private final RegistryObject<RedstoneFactoryBlock> block;
        private final RegistryObject<BlockItem> item;

        Variant(String id, FactoryTier tier, int capacity, Process process) {
            this.tier = tier;
            this.capacity = capacity;
            this.process = process;
            block = BLOCKS.register(id, () -> new RedstoneFactoryBlock(this));
            item = ITEMS.register(id, () -> new BlockItem(block.get(), new Item.Properties().stacksTo(1)));
        }

        public FactoryTier tier() { return tier; }
        public int lines() { return this == WET_SIEVE ? 1 : tier.processes; }
        public int sharedStackLimit(ItemStack stack) { return stack.isDamageableItem() ? 1 : lines() * stack.getMaxStackSize(); }
        public int capacity() { return capacity; }
        public Process process() { return process; }
        public boolean usesSharedRecipeItem() { return process == Process.CHILLING || process == Process.PRESSING; }
        public boolean supportsCatalyst() { return process == Process.PULVERIZING || process == Process.INDUCTION || process == Process.INSOLATING; }
        public boolean hasCatalyst() { return supportsCatalyst() || usesSharedRecipeItem(); }
        public boolean hasFluidTanks() { return tankCount() > 0; }
        public boolean hasFluidInput() { return process.intakeCapacity > 0; }
        public int outputTankStart() { return hasFluidInput() ? 1 : 0; }
        public int tankCount() { return outputTankStart() + process.outletCapacities.length; }
        public int tankCapacity(int tank) {
            return tank < outputTankStart() ? process.intakeCapacity : process.outletCapacities[tank - outputTankStart()];
        }
        public int feedRows() { return process.feedRows; }
        public int feedSlots() { return lines() * feedRows(); }
        public int inputSlots() { return feedSlots() + (hasCatalyst() ? lines() : 0); }
        public int outputsPerLine() { return process.outputsPerLine; }
        public int outputStart(int line) { return inputSlots() + line * outputsPerLine(); }
        public int inventorySize() { return outputStart(lines()); }
        public RedstoneFactoryBlock block() { return block.get(); }
        public BlockEntityType<RedstoneFactoryTile> tileType() {
            return switch (process) {
                case SMELTING -> TILE.get();
                case PULVERIZING -> PULVERIZING_TILE.get();
                case SAWING -> SAWING_TILE.get();
                case INDUCTION -> INDUCTION_TILE.get();
                case REFINING -> REFINING_TILE.get();
                case BOTTLING -> BOTTLING_TILE.get();
                case CRYSTALLIZING -> CRYSTALLIZING_TILE.get();
                case MELTING -> MELTING_TILE.get();
                case CENTRIFUGING -> CENTRIFUGING_TILE.get();
                case PYROLYZING -> PYROLYZING_TILE.get();
                case CHILLING -> CHILLING_TILE.get();
                case PRESSING -> PRESSING_TILE.get();
                case INSOLATING -> INSOLATING_TILE.get();
                case BREWING -> BREWING_TILE.get();
                case WET_SIEVING -> SIEVING_TILE.get();
            };
        }

        public Variant next() {
            return tier == FactoryTier.ULTIMATE ? null : values()[ordinal() + 1];
        }
    }

    public enum Process {
        SMELTING("furnace", 1, 1, 0),
        PULVERIZING("pulverizer", 1, 4, 0),
        SAWING("sawmill", 1, 4, 0),
        INDUCTION("smelter", 3, 4, 0),
        REFINING("refinery", 0, 1, 4000, 8000, 8000),
        BOTTLING("bottler", 1, 1, 8000),
        CRYSTALLIZING("crystallizer", 2, 1, 8000),
        MELTING("crucible", 1, 0, 0, 8000),
        CENTRIFUGING("centrifuge", 1, 4, 0, 4000),
        PYROLYZING("pyrolyzer", 1, 4, 0, 4000),
        CHILLING("chiller", 0, 1, 8000),
        PRESSING("press", 1, 1, 0, 4000),
        INSOLATING("insolator", 1, 4, 4000),
        BREWING("brewer", 1, 0, 4000, 8000),
        WET_SIEVING("wet_sieving", 1, 2, 4000);

        private final String machine;
        private final int feedRows;
        private final int outputsPerLine;
        private final int intakeCapacity;
        private final int[] outletCapacities;

        Process(String machine, int feedRows, int outputsPerLine, int intakeCapacity, int... outletCapacities) {
            this.machine = machine;
            this.feedRows = feedRows;
            this.outputsPerLine = outputsPerLine;
            this.intakeCapacity = intakeCapacity;
            this.outletCapacities = outletCapacities;
        }

        public String machine() { return machine; }
    }
}
