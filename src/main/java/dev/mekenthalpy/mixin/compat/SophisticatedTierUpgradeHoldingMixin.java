package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.sophisticatedstorage.SophisticatedHolding;
import dev.mekenthalpy.item.Holding;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.p3pp3rf1y.sophisticatedstorage.block.StorageBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedstorage.item.StorageTierUpgradeItem$StorageTierUpgradeDefinition", remap = false)
abstract class SophisticatedTierUpgradeHoldingMixin {
    @ModifyReturnValue(method = "upgradeStorageBlock", at = @At("RETURN"))
    private StorageBlockEntity mekenthalpy$keepTierUpgradeHolding(StorageBlockEntity result, BlockPos pos, Level level,
                                                                  StorageBlockEntity previous) {
        var enchantments = SophisticatedHolding.enchantments(previous);
        if (SophisticatedHolding.supports(result) && Holding.present(enchantments)) {
            SophisticatedHolding.setEnchantments(result, enchantments);
        }
        return result;
    }
}
