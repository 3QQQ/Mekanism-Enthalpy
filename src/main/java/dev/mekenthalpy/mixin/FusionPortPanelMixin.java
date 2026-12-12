package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.mekanism.MultiblockGeneratorSupport;
import dev.mekenthalpy.menu.MachineAugmentControl;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.common.block.prefab.BlockBasicMultiblock;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockBasicMultiblock.class, remap = false)
abstract class FusionPortPanelMixin {
    @Inject(method = "useWithoutItem", at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$openControllerFromPort(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit,
            CallbackInfoReturnable<InteractionResult> callback) {
        if (callback.getReturnValue() != InteractionResult.PASS || player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()) return;
        var port = level.getBlockEntity(pos);
        if (!MultiblockGeneratorSupport.isFormedFusionPort(port)) return;
        if (level.isClientSide()) {
            callback.setReturnValue(InteractionResult.SUCCESS);
        } else if (player instanceof ServerPlayer serverPlayer && MultiblockGeneratorSupport.ready(port)
                && MultiblockGeneratorSupport.ruleHost(port) instanceof TileEntityMekanism controller
                && MultiblockGeneratorSupport.connectsToController(port, controller)) {
            if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, level, pos, port)) {
                callback.setReturnValue(InteractionResult.FAIL);
                return;
            }
            var result = controller.openGui(player);
            if (result.consumesAction() && serverPlayer.containerMenu instanceof MekanismTileContainer<?> menu
                    && menu.getTileEntity() == controller && ((MachineAugmentControl.MenuView) menu).mekenthalpy$parts() instanceof MachineAugmentControl.View view) {
                view.openedFromPort(pos);
            }
            callback.setReturnValue(result);
        }
    }
}
