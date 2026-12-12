package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekGeneration;
import mekanism.api.math.FloatingLong;
import mekanism.common.tile.base.TileEntityMekanism;
import dev.mekenthalpy.integration.thermal.MekEnergyBudget;
import mekanism.common.registries.MekanismGases;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

@Pseudo
@Mixin(targets = "mekanism.generators.common.tile.TileEntityGasGenerator", remap = false)
abstract class MekGasGeneratorMixin implements MekGeneration.Gas {
    @Shadow private long burnTicks;
    @Shadow private int maxBurnTicks;
    @Shadow private FloatingLong generationRate;

    // MEK refreshes the fuel yield immediately before getToUse and uses the result to debit and credit the same burn.
    @Inject(method = "getToUse", at = @At("HEAD"), cancellable = true)
    private void mekenthalpy$burn(CallbackInfoReturnable<Long> callback) {
        var tile = (TileEntityMekanism) (Object) this;
        var stats = MekGeneration.of(tile);
        if ((!stats.fasterBurn() && !stats.efficient()) || generationRate.isZero()) {
            return;
        }
        var tank = tile.getGasTanks(null).get(0);
        if (tank.isEmpty() || tank.getCapacity() <= 0) {
            return;
        }
        // Hydrogen from an electrolytic separator must never receive an energy bonus.
        if (stats.efficient() && tank.getType() == MekanismGases.ETHENE.get()) {
            generationRate = generationRate.multiply(1.25);
        }
        long fuel = tank.getStored() > (Long.MAX_VALUE - burnTicks) / Math.max(1, maxBurnTicks)
                ? Long.MAX_VALUE : burnTicks + tank.getStored() * maxBurnTicks;
        long rate = (long) Math.ceil(256D * tank.getStored() / tank.getCapacity()) * (stats.fasterBurn() ? 2 : 1);
        var room = tile.getEnergyContainers(null).get(0).getNeeded();
        callback.setReturnValue(Math.min(Math.min(rate, fuel), MekEnergyBudget.available(room, generationRate)));
    }
}
