package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Both installers restore patterns after either parseUpgradeData or copyMekanismComponents. */
@Pseudo
@Mixin(targets = {"com.beipuo.mekenergistics.item.MeTierInstallerItem", "com.beipuo.mekenergistics.item.MeInstallerUpgradeHandler"}, remap = false)
abstract class MeFactoryTransferMixin {
    @Inject(method = {"tryInstall", "upgrade"}, require = 0, at = @At(value = "INVOKE",
            target = "Lcom/beipuo/mekenergistics/blockentity/support/MePatternSlotTransfer;load(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/nbt/CompoundTag;)V"))
    private static void mekenthalpy$transferParts(CallbackInfoReturnable<InteractionResult> cir, @Local BlockEntity previous,
            @Local TileEntityMekanism target) {
        MekanismMachineSupport.carryAddonParts(previous, target);
    }
}
