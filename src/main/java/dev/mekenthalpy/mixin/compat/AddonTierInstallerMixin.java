package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import dev.mekenthalpy.integration.mekanism.AugmentableEnergyBuffer;
import dev.mekenthalpy.integration.mekanism.GeneratorUpgradeData;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeStorageHolding;
import dev.mekenthalpy.item.Holding;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.upgrade.IUpgradeData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.jerry.mekextras.common.item.ItemExtraTierInstaller",
        "fr.iglee42.evolvedmekanism.items.ItemMaxTierInstaller"}, remap = false)
abstract class AddonTierInstallerMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"))
    private boolean mekenthalpy$checkDestination(Level level, BlockPos pos, BlockState target, Operation<Boolean> original,
            @Local BlockEntity previous, @Local Player player) {
        if (previous instanceof TileEntityMekanism generator && GeneratorUpgradeData.handles(generator) && GeneratorUpgradeData.isCreative(target)
                && MachineUpgrades.hasInstalledParts(generator)) {
            player.displayClientMessage(Component.translatable("message.mekenthalpy.remove_parts_before_creative_generator"), true);
            return false;
        }
        if (previous instanceof TileEntityMekanism source && MekanismMachineSupport.isNativeUpgradeHost(source)
                && MekanismMachineSupport.needsCarrying(source) && !MekanismMachineSupport.supportsAddonTierDestination(target)) {
            var creativeStorage = NativeStorageHolding.creativeStorageKind(target.getBlock().asItem());
            if (creativeStorage != null && creativeStorage == NativeStorageHolding.kind(source)) {
                if (!MachineUpgrades.hasInstalledParts(source) && !Holding.present(NativeStorageHolding.enchantments(source))) {
                    return original.call(level, pos, target);
                }
                player.displayClientMessage(Component.translatable("message.mekenthalpy.remove_parts_before_creative_storage"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.mekenthalpy.remove_parts_before_addon_tier"), true);
            }
            return false;
        }
        return original.call(level, pos, target);
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;parseUpgradeData(Lnet/minecraft/core/HolderLookup$Provider;Lmekanism/common/upgrade/IUpgradeData;)V"))
    private void mekenthalpy$carryParts(TileEntityMekanism destination, HolderLookup.Provider registries, IUpgradeData data,
            Operation<Void> original, @Local BlockEntity previous) {
        original.call(destination, registries, data);
        if (data instanceof GeneratorUpgradeData) return;
        if (!(previous instanceof TileEntityMekanism source) || !MekanismMachineSupport.isNativeUpgradeHost(source)
                || !MekanismMachineSupport.isNativeUpgradeHost(destination) || !MekanismMachineSupport.needsCarrying(source)) {
            return;
        }

        MachineUpgrades.moveInstalledParts(source, destination);
        if (NativeStorageHolding.supports(source) && NativeStorageHolding.supports(destination)) {
            var enchantments = NativeStorageHolding.enchantments(source);
            if (!enchantments.isEmpty()) {
                NativeStorageHolding.applyEnchantments(destination, enchantments);
            }
        }
        var sourceEnergy = MekanismMachineSupport.firstEnergy(source);
        if (sourceEnergy != null && MekanismMachineSupport.firstEnergy(destination) instanceof AugmentableEnergyBuffer buffer) {
            buffer.restoreEnergy(sourceEnergy.getEnergy());
        }
        var sourceTanks = source.getChemicalTanks(null);
        var targetTanks = destination.getChemicalTanks(null);
        if (sourceTanks.size() == 1 && targetTanks.size() == 1
                && sourceTanks.getFirst() instanceof AugmentableChemicalTank oldTank
                && targetTanks.getFirst() instanceof AugmentableChemicalTank newTank) {
            newTank.setStackUnchecked(oldTank.getStack().copy());
        }
    }
}
