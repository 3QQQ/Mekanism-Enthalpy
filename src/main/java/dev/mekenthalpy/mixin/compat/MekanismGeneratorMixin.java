package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableMachineEnergy;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.ISyncableData;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.registries.BuiltInRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntityGenerator", "com.jerry.mekmm.common.tile.prefab.TileEntityMoreMachineGenerator",
        "com.CompactMekanismMachines.common.tile.TileEntityGenerator"}, remap = false)
abstract class MekanismGeneratorMixin implements NativeGenerator.OutputLimit {
    @Shadow(remap = false) protected abstract ISyncableData syncableMaxOutput();
    @Shadow(remap = false) public abstract long getMaxOutput();

    @WrapOperation(method = "getInitialEnergyContainers", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;output(JLmekanism/api/IContentsListener;)Lmekanism/common/capabilities/energy/BasicEnergyContainer;"))
    private BasicEnergyContainer mekenthalpy$generatorBuffer(long nativeCapacity, IContentsListener listener, Operation<BasicEnergyContainer> original) {
        return AugmentableMachineEnergy.generatorOutput((TileEntityMekanism) (Object) this, nativeCapacity, listener);
    }

    @ModifyReturnValue(method = "getMaxOutput", at = @At("RETURN"))
    private long mekenthalpy$exportRate(long nativeRate) {
        return MachineUpgrades.generatorExportRate((TileEntityMekanism) (Object) this, nativeRate);
    }

    @Override
    public long mekenthalpy$maxOutput() {
        return getMaxOutput();
    }

    @Override
    public void mekenthalpy$trackOutput(MekanismContainer menu) {
        var tile = (TileEntityMekanism) (Object) this;
        // Gas generators and Mekanism solar/lunar subclasses already register the same tracker.
        var id = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock());
        if (tile instanceof NativeGenerator.Wind || switch (id.toString()) {
            case "mekanismgenerators:bio_generator", "mekanismgenerators:heat_generator",
                    "mekmm:large_heat_generator", "mekmm:solar_heat_generator" -> true;
            default -> false;
        }) menu.track(syncableMaxOutput());
        if (tile instanceof NativeGenerator.BioFuel bio) {
            bio.mekenthalpy$trackBioProduction(menu);
        }
    }
}
