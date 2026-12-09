package dev.mekenthalpy.machine;

import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.block.prefab.BlockTile;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

public class FluidMachineBlock<TILE extends TileEntityMekanism> extends BlockTile<TILE, Machine<TILE>> {
    protected FluidMachineBlock(Machine<TILE> type) {
        super(type, properties -> properties.mapColor(MapColor.METAL));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                               Player player, InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && !player.isSecondaryUseActive() && FluidUtil.getFluidHandler(stack).isPresent()) {
            if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) {
                return ItemInteractionResult.CONSUME;
            }
        }
        return super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
}
