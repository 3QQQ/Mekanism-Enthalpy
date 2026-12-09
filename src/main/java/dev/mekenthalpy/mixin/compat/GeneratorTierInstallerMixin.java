package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.GeneratorUpgradeData;
import mekanism.common.item.ItemTierInstaller;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.ITierUpgradable;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(value = ItemTierInstaller.class, targets = "fr.iglee42.evolvedmekanism.items.ItemMaxTierInstaller", remap = false)
abstract class GeneratorTierInstallerMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/interfaces/ITierUpgradable;getUpgradeData(Lnet/minecraft/core/HolderLookup$Provider;)Lmekanism/common/upgrade/IUpgradeData;"))
    private IUpgradeData mekenthalpy$captureGenerator(ITierUpgradable source, HolderLookup.Provider registries, Operation<IUpgradeData> original,
            @Local(ordinal = 1) BlockState target) {
        var data = original.call(source, registries);
        return source instanceof TileEntityMekanism tile && GeneratorUpgradeData.handles(tile) && GeneratorUpgradeData.isTieredFamily(target)
                ? GeneratorUpgradeData.capture(tile, data) : data;
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;parseUpgradeData(Lnet/minecraft/core/HolderLookup$Provider;Lmekanism/common/upgrade/IUpgradeData;)V"))
    private void mekenthalpy$restoreGenerator(TileEntityMekanism destination, HolderLookup.Provider registries, IUpgradeData data, Operation<Void> original) {
        if (data instanceof GeneratorUpgradeData saved) {
            if (saved.original() != null) original.call(destination, registries, saved.original());
            destination.applyComponentsFromItemStack(saved.carried());
        } else {
            original.call(destination, registries, data);
        }
    }
}
