package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.AddonAdvancedFactory;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.example.mekanismmagic.integration.universal.UniversalFactoryBlockEntity", remap = false)
abstract class MagicUniversalFactoryMixin implements AddonAdvancedFactory {
    @ModifyExpressionValue(method = "tickLane", at = @At(value = "INVOKE",
            target = "Lmekanism/common/util/MekanismUtils;getEnergyPerTick(Lmekanism/common/tile/interfaces/IUpgradeTile;J)J"))
    private long mekenthalpy$applyEnergyEfficiency(long nativeUsage) {
        return MachineUpgrades.addonEnergyUsage((BlockEntity) (Object) this, nativeUsage);
    }
}
