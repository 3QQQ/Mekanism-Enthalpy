package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.integration.mekanism.SolarMoonlight;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.IContentsListener;
import mekanism.api.IEvaporationSolar;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.pockyl.mekanismadvancedgenerators.blockentity.SolarGeneratorBlockEntity", remap = false)
abstract class AdvancedSolarGeneratorMixin implements NativeGenerator.Solar, NativeGenerator.OutputLimit {
    @Shadow(remap = false) protected abstract long configuredGeneration();
    @Shadow(remap = false) public abstract long getMaxOutput();

    @WrapOperation(method = "getInitialEnergyContainers", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;output(JLmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/BasicEnergyContainer;"))
    private BasicEnergyContainer mekenthalpy$withBufferAugments(long capacity, IContentsListener listener, Operation<BasicEnergyContainer> original) {
        return AugmentableMachineEnergy.generatorOutput((TileEntityMekanism) (Object) this, capacity, listener);
    }

    @ModifyReturnValue(method = "getMaxOutput", at = @At("RETURN"))
    private long mekenthalpy$exportRate(long nativeRate) {
        return MachineUpgrades.generatorExportRate((TileEntityMekanism) (Object) this, nativeRate);
    }

    @Override
    public long mekenthalpy$maxOutput() {
        return getMaxOutput();
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "FIELD",
            target = "Lcom/pockyl/mekanismadvancedgenerators/blockentity/SolarGeneratorBlockEntity;seesSun:Z", opcode = Opcodes.GETFIELD))
    private boolean mekenthalpy$allowMoonlight(boolean seesSun, @Share("moonlightFE") LocalLongRef moonlight) {
        if (!seesSun) {
            var tile = (TileEntityMekanism) (Object) this;
            moonlight.set(SolarMoonlight.generation(tile, configuredGeneration(), tile instanceof IEvaporationSolar));
        }
        return seesSun || moonlight.get() > 0;
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lcom/pockyl/mekanismadvancedgenerators/blockentity/SolarGeneratorBlockEntity;getProduction()J"))
    private long mekenthalpy$applySolarOutput(long dayProduction, @Share("moonlightFE") LocalLongRef moonlight) {
        long offered = moonlight.get() > 0 ? moonlight.get() : dayProduction;
        var tile = (TileEntityMekanism) (Object) this;
        return offered > 0 && MachineUpgrades.hasInstalledParts(tile)
                ? MachineUpgrades.stats(tile).renewableGeneration(offered) : offered;
    }
}
