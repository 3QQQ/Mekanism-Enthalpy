package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mekenthalpy.integration.mekanism.MagicMachineHost;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.example.mekanismmagic.blockentity.NativeSpiritFactoryBlockEntity",
        "com.example.mekanismmagic.integration.arsnouveau.ImbuementFactoryBlockEntity",
        "com.example.mekanismmagic.integration.naturesaura.NatureAltarFactoryBlockEntity",
        "com.example.mekanismmagic.integration.mekextras.ExtraSpiritFactoryBlockEntity",
        "com.example.mekanismmagic.integration.mekextras.ExtraImbuementFactoryBlockEntity",
        "com.example.mekanismmagic.integration.mekextras.ExtraNatureAltarFactoryBlockEntity"}, remap = false)
abstract class MagicNativeFactoriesMixin implements MagicMachineHost {
    @ModifyExpressionValue(method = {"recipeEnergyUsage()J", "lambda$createNewCachedRecipe$15()J", "lambda$createNewCachedRecipe$16()J"},
            at = @At(value = "INVOKE", target = "Lmekanism/common/util/MekanismUtils;getEnergyPerTick(Lmekanism/common/tile/interfaces/IUpgradeTile;J)J"),
            require = 0)
    private long mekenthalpy$applyEnergyEfficiency(long nativeUsage) {
        return MachineUpgrades.addonEnergyUsage((BlockEntity) (Object) this, nativeUsage);
    }
}
