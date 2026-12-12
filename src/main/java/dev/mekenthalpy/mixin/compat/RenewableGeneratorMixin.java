package dev.mekenthalpy.mixin.compat;

import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import mekanism.api.math.MathUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntitySolarGenerator", "mekanism.generators.common.tile.TileEntityWindGenerator",
        "com.jerry.meklg.common.tile.generator.TileEntityLargeWindGenerator",
        "com.CompactMekanismMachines.common.tile.TileEntityCompressedWindGenerator", "jp.example.mekanismgizmo.block.WindFusionBlockEntity",
        "com.pockyl.mekanismadvancedgenerators.blockentity.SolarGeneratorBlockEntity"}, remap = false)
abstract class RenewableGeneratorMixin implements NativeGenerator.ProductionMeter {
    @Unique private long mekenthalpy$lastProduction;

    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void mekenthalpy$beginGenerationTick(CallbackInfoReturnable<Boolean> callback) {
        mekenthalpy$lastProduction = 0;
    }

    @Override
    public void mekenthalpy$recordProduction(long accepted) {
        mekenthalpy$lastProduction = MathUtils.addClamped(mekenthalpy$lastProduction, accepted);
    }

    @Override
    public long mekenthalpy$lastProduction() {
        return mekenthalpy$lastProduction;
    }
}
