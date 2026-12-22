package dev.mekenthalpy.duct;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class DuctBlock extends BaseEntityBlock {
    enum Collar implements StringRepresentable {
        NONE, DOWN, UP, NORTH, SOUTH, WEST, EAST;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }
    private static final EnumProperty<Collar> COLLAR = EnumProperty.create("collar", Collar.class);
    private final VoxelShape[][] shapes;

    private static VoxelShape[][] createShapes(int width) {
        double lo = (16 - width) / 2D, hi = 16 - lo;
        var core = box(lo, lo, lo, hi, hi, hi);
        var arms = new VoxelShape[]{box(lo,0,lo,hi,lo,hi), box(lo,hi,lo,hi,16,hi),
              box(lo,lo,0,hi,hi,lo), box(lo,lo,hi,hi,hi,16), box(0,lo,lo,lo,hi,hi), box(hi,lo,lo,16,hi,hi)};
        var collars = new VoxelShape[]{box(3,0,3,13,4,13), box(3,12,3,13,16,13),
              box(3,3,0,13,13,4), box(3,3,12,13,13,16), box(0,3,3,4,13,13), box(12,3,3,16,13,13)};
        var result = new VoxelShape[64][7];
        for (int mask = 0; mask < 64; mask++) {
            VoxelShape shape = core;
            for (int i = 0; i < 6; i++) if ((mask & (1 << i)) != 0) shape = Shapes.or(shape, arms[i]);
            result[mask][0] = shape;
            for (int i = 0; i < 6; i++) result[mask][i + 1] = Shapes.or(shape, arms[i], collars[i]);
        }
        return result;
    }

    public static Direction attachmentFace(BlockState state) {
        int index = state.getValue(COLLAR).ordinal() - 1;
        return index < 0 ? null : Direction.values()[index];
    }

    public static boolean coverOpening(BlockState state, Direction side) {
        return state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side))
              || state.getValue(COLLAR).ordinal() == side.ordinal() + 1;
    }

    final Ducts.Medium medium;

    final boolean powered;

    public DuctBlock(Ducts.Medium medium, boolean powered, int width) {
        super(Properties.of().strength(1.5F, 4).noOcclusion().dynamicShape().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK));
        this.medium = medium;
        this.powered = powered;
        this.shapes = createShapes(width);
        var state = defaultBlockState().setValue(COLLAR, Collar.NONE);
        for (var prop : PipeBlock.PROPERTY_BY_DIRECTION.values()) state = state.setValue(prop, false);
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<DuctBlock> codec() { return MapCodec.unit(this); }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COLLAR);
        PipeBlock.PROPERTY_BY_DIRECTION.values().forEach(prop -> builder.add(prop));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new DuctTile(pos, state); }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (var side : Direction.values()) {
            if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side)))
                mask |= 1 << side.ordinal();
        }
        VoxelShape shape = shapes[mask][state.getValue(COLLAR).ordinal()];
        if (level.getBlockEntity(pos) instanceof DuctTile duct) {
            for (var side : Direction.values()) if (duct.covered(side)) {
                for (var bounds : DuctCoverGeometry.boxes(side, coverOpening(state, side))) {
                    shape = Shapes.or(shape, box(bounds.minX, bounds.minY, bounds.minZ, bounds.maxX, bounds.maxY, bounds.maxZ));
                }
            }
        }
        return shape;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DuctTile duct) duct.refreshSoon();
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!(level.getBlockEntity(pos) instanceof DuctTile duct)) return;
        if (duct.refresh) {
            duct.refresh = false;
            duct.invalidateGraph();
            var next = state.setValue(COLLAR, duct.face == null ? Collar.NONE : Collar.values()[duct.face.ordinal() + 1]);
            for (var side : Direction.values()) next = next.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), duct.connected(side));
            if (next != state) level.setBlock(pos, next, Block.UPDATE_CLIENTS);
        }
        if (duct.pump()) level.scheduleTick(pos, this, 1);
    }

    // A click on the side of an arm selects its axis, even against a solid inventory.
    private static Direction port(BlockHitResult hit) {
        var p = hit.getLocation().subtract(hit.getBlockPos().getCenter());
        return Math.max(Math.abs(p.x), Math.max(Math.abs(p.y), Math.abs(p.z))) > 0.251
              ? Direction.getNearest(p.x, p.y, p.z) : hit.getDirection();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
          Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.is(Ducts.COVER.get()) && !player.isSpectator() && player.mayBuild()
              && level.mayInteract(player, pos) && level.getBlockEntity(pos) instanceof DuctTile tile) {
            if (!level.isClientSide) {
                if (DuctCover.isBlank(stack)) {
                    player.displayClientMessage(Component.translatable("tooltip.mekenthalpy.cover_bind"), true);
                } else if (tile.attachCover(port(hit), stack)) {
                    if (!player.hasInfiniteMaterials()) stack.shrink(1);
                } else player.displayClientMessage(Component.translatable("message.mekenthalpy.cover_invalid"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!player.isSpectator() && player.mayBuild() && level.getBlockEntity(pos) instanceof DuctTile tile && tile.supports(stack)) {
            if (!level.isClientSide) {
                if (tile.attach(port(hit), stack)) {
                    if (!player.hasInfiniteMaterials()) stack.shrink(1);
                    tile.describe(player);
                } else player.displayClientMessage(Component.translatable("message.mekenthalpy.duct_busy"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && !player.isSpectator() && level.getBlockEntity(pos) instanceof DuctTile tile) {
            if (player.mayBuild() && player.isShiftKeyDown()) {
                var covered = tile.covered(port(hit));
                var removed = covered && level.mayInteract(player, pos) ? tile.detachCover(port(hit)) : covered ? ItemStack.EMPTY : tile.detach();
                if (!removed.isEmpty() && !player.hasInfiniteMaterials()) player.getInventory().placeItemBackInInventory(removed);
                tile.describe(player);
            } else if (player instanceof net.minecraft.server.level.ServerPlayer server && tile.canConfigure(player) && tile.face != null) {
                DuctPortMenu.open(server, tile);
            } else tile.describe(player);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.mekenthalpy.duct_" + medium.name().toLowerCase(java.util.Locale.ROOT)));
        if (stack.is(Ducts.CRYO.get().asItem())) tooltip.add(Component.translatable("tooltip.mekenthalpy.cryo_energy_duct"));
        if (powered) tooltip.add(Component.translatable("tooltip.mekenthalpy.duct_powered"));
        tooltip.add(Component.translatable("tooltip.mekenthalpy.duct_use"));
        if (stack.has(Ducts.CONTENTS.get())) tooltip.add(Component.translatable("tooltip.mekenthalpy.duct_loaded"));
    }
}
