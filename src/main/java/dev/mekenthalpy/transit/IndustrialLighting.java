package dev.mekenthalpy.transit;

import com.mojang.serialization.MapCodec;
import dev.mekenthalpy.Enthalpy;
import mekanism.api.IConfigCardAccess;
import mekanism.common.capabilities.Capabilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Dyeable lights with the native redprint/configuration card interface. */
public final class IndustrialLighting {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Enthalpy.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Enthalpy.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> TILES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Enthalpy.MOD_ID);
    public static final net.neoforged.neoforge.registries.DeferredBlock<Lamp> ILLUMINATOR =
          BLOCKS.register("glowstone_illuminator", Lamp::new);
    public static final net.neoforged.neoforge.registries.DeferredBlock<Lamp> LUMIUM =
          BLOCKS.register("lumium_lamp", Lamp::new);
    private static final net.neoforged.neoforge.registries.DeferredHolder<BlockEntityType<?>, BlockEntityType<Settings>> TILE =
          TILES.register("industrial_light", () -> BlockEntityType.Builder.of(Settings::new, ILLUMINATOR.get(), LUMIUM.get()).build(null));

    public static void register(IEventBus bus) {
        ITEMS.registerSimpleBlockItem(ILLUMINATOR);
        ITEMS.registerSimpleBlockItem(LUMIUM);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TILES.register(bus);
        bus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) ->
              event.registerBlockEntity(Capabilities.CONFIG_CARD, TILE.get(), (tile, side) -> tile));
    }

    enum Mode implements StringRepresentable {
        ALWAYS, SIGNAL, INVERTED;
        @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
    static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);

    public static final class Lamp extends BaseEntityBlock {
        Lamp() {
            super(Properties.of().strength(1.5F).lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 15 : 0));
            registerDefaultState(defaultBlockState().setValue(COLOR, DyeColor.WHITE).setValue(MODE, Mode.ALWAYS)
                  .setValue(BlockStateProperties.LIT, true));
        }

        @Override protected MapCodec<Lamp> codec() { return MapCodec.unit(this); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(COLOR, MODE, BlockStateProperties.LIT);
        }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Settings(pos, state); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return powered(defaultBlockState(), context.getLevel().hasNeighborSignal(context.getClickedPos()));
        }
        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
            super.setPlacedBy(level, pos, state, placer, stack);
            if (!level.isClientSide) level.setBlockAndUpdate(pos, powered(level.getBlockState(pos), level.hasNeighborSignal(pos)));
        }
        private static BlockState powered(BlockState state, boolean signal) {
            boolean lit = switch (state.getValue(MODE)) {
                case ALWAYS -> true;
                case SIGNAL -> signal;
                case INVERTED -> !signal;
            };
            return state.setValue(BlockStateProperties.LIT, lit);
        }
        @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block other, BlockPos from, boolean moved) {
            if (!level.isClientSide) level.setBlockAndUpdate(pos, powered(state, level.hasNeighborSignal(pos)));
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
              Player player, InteractionHand hand, BlockHitResult hit) {
            if (stack.getItem() instanceof DyeItem dye && player.mayBuild() && !player.isSpectator()) {
                if (!level.isClientSide && state.getValue(COLOR) != dye.getDyeColor() && level.mayInteract(player, pos)) {
                    level.setBlockAndUpdate(pos, state.setValue(COLOR, dye.getDyeColor()));
                    if (!player.hasInfiniteMaterials()) stack.shrink(1);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (player.isShiftKeyDown() && player.mayBuild() && !player.isSpectator() && !level.isClientSide && level.mayInteract(player, pos)) {
                Mode mode = Mode.values()[(state.getValue(MODE).ordinal() + 1) % Mode.values().length];
                level.setBlockAndUpdate(pos, powered(state.setValue(MODE, mode), level.hasNeighborSignal(pos)));
                player.displayClientMessage(Transit.text("lamp_" + mode.getSerializedName()), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static final class Settings extends BlockEntity implements IConfigCardAccess {
        Settings(BlockPos pos, BlockState state) { super(TILE.get(), pos, state); }
        @Override public Block getConfigurationDataType() { return getBlockState().getBlock(); }
        @Override public boolean isConfigurationDataCompatible(Block block) { return block instanceof Lamp; }
        @Override public CompoundTag getConfigurationData(HolderLookup.Provider registries, Player player) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("color", getBlockState().getValue(COLOR).getId());
            tag.putString("mode", getBlockState().getValue(MODE).getSerializedName());
            return tag;
        }
        @Override public void setConfigurationData(HolderLookup.Provider registries, Player player, CompoundTag tag) {
            if (level == null || level.isClientSide || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player, worldPosition)) return;
            int color = tag.getInt("color");
            if (color < 0 || color > 15) return;
            for (Mode mode : Mode.values()) {
                if (mode.getSerializedName().equals(tag.getString("mode"))) {
                    var state = getBlockState().setValue(COLOR, DyeColor.byId(color)).setValue(MODE, mode);
                    level.setBlockAndUpdate(worldPosition, Lamp.powered(state, level.hasNeighborSignal(worldPosition)));
                    return;
                }
            }
        }
        @Override public void configurationDataSet() { setChanged(); }
    }

    /** Preview the stored dye and mode as this lamp would appear without a redstone signal. */
    public static float itemAppearance(ItemStack stack) {
        var state = stack.getOrDefault(net.minecraft.core.component.DataComponents.BLOCK_STATE,
              net.minecraft.world.item.component.BlockItemStateProperties.EMPTY)
              .apply(((net.minecraft.world.item.BlockItem) stack.getItem()).getBlock().defaultBlockState());
        int color = state.getValue(COLOR).getId();
        return (2 * color + (Lamp.powered(state, false).getValue(BlockStateProperties.LIT) ? 1 : 0)) / 32F;
    }

    private IndustrialLighting() {}
}
