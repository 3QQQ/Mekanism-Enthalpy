package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.integration.mekanism.MagicMachineHost;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.example.mekanismmagic.blockentity.NativeMagicMachineBlockEntity", remap = false)
abstract class MagicMachineMixin implements MagicMachineHost {
    @ModifyReturnValue(method = "energyUsagePerTick", at = @At("RETURN"))
    private long mekenthalpy$applyEnergyEfficiency(long nativeUsage) {
        return MachineUpgrades.addonEnergyUsage((BlockEntity) (Object) this, nativeUsage);
    }
}
