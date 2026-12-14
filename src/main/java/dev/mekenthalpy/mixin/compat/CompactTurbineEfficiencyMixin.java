package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableDouble;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.CompactMekanismMachines.common.tile.TileEntityCompactIndustrialTurbine", remap = false)
abstract class CompactTurbineEfficiencyMixin implements NativeGenerator.SteamTurbine {
    @Shadow(remap = false) public long clientFlow;
    @Shadow(remap = false) public static double getEnergyMultiplier() { throw new AssertionError(); }
    @Shadow(remap = false) public static double getRate() { throw new AssertionError(); }

    @Unique private long mekenthalpy$production;
    @Unique private double mekenthalpy$clientMaximum;

    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void mekenthalpy$resetMeters(CallbackInfoReturnable<Boolean> callback) {
        // The addon's early exit for an empty tank or a redstone stop leaves the old flow on screen.
        clientFlow = 0;
        mekenthalpy$production = 0;
    }

    @ModifyExpressionValue(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lcom/CompactMekanismMachines/common/tile/TileEntityCompactIndustrialTurbine;getEnergyMultiplier()D"))
    private double mekenthalpy$boostYield(double perSteam) {
        return mekenthalpy$steamYield(perSteam);
    }

    @Unique
    private double mekenthalpy$steamYield(double perSteam) {
        // Change the conversion before the addon's headroom check, steam debit and condensate credit.
        var tile = (TileEntityMekanism) (Object) this;
        if (perSteam < 1.0E-5 || !Double.isFinite(perSteam) || !MachineUpgrades.hasInstalledParts(tile)) return perSteam;
        double boosted = perSteam * MachineUpgrades.stats(tile).generatorEfficiencyMultiplier().doubleValue();
        return Double.isFinite(boosted) ? boosted : perSteam;
    }

    @WrapOperation(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/api/energy/IEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"))
    private long mekenthalpy$meterOutput(IEnergyContainer buffer, long amount, Action action, AutomationType automation,
            Operation<Long> original) {
        long remainder = original.call(buffer, amount, action, automation);
        if (action.execute()) mekenthalpy$production = amount - remainder;
        return remainder;
    }

    @ModifyReturnValue(method = "getProductionRate", at = @At("RETURN"))
    private long mekenthalpy$actualProduction(long nominal) {
        return mekenthalpy$production;
    }

    @ModifyReturnValue(method = "getMaxProduction", at = @At("RETURN"))
    private double mekenthalpy$maxProduction(double nominal) {
        var tile = (TileEntityMekanism) (Object) this;
        if (tile.getLevel() instanceof ServerLevel world && world.getServer().isSameThread() && !tile.isRemoved()) {
            return Math.min(Double.MAX_VALUE, getRate() * mekenthalpy$steamYield(getEnergyMultiplier()));
        }
        return mekenthalpy$clientMaximum;
    }

    @Override
    public void mekenthalpy$trackOutput(MekanismContainer menu) {
        menu.track(SyncableLong.create(this::getProductionRate, value -> mekenthalpy$production = value));
        menu.track(SyncableDouble.create(this::getMaxProduction, value -> mekenthalpy$clientMaximum = value));
    }
}
