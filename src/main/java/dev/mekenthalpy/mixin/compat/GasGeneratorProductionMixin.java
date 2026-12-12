package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.MekanismMachineSupport;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.math.BigDecimal;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.attribute.ChemicalAttributes;
import mekanism.api.datamaps.IMekanismDataMapTypes;
import mekanism.api.datamaps.chemical.attribute.ChemicalFuel;
import mekanism.api.math.MathUtils;
import mekanism.common.capabilities.energy.BasicEnergyContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = {"mekanism.generators.common.tile.TileEntityGasGenerator",
        "com.jerry.meklg.common.tile.generator.TileEntityLargeGasGenerator"}, remap = false)
abstract class GasGeneratorProductionMixin implements NativeGenerator.Gas {
    @Shadow(remap = false) private long generationRate;
    @Shadow(remap = false) private long burnTicks;
    @Shadow(remap = false) private int maxBurnTicks;
    @Unique private MachineUpgrades.Stats mekenthalpy$fuelStats;
    @Unique private long mekenthalpy$etheneYield;
    @Unique private long mekenthalpy$creditedEtheneEnergy = -1;

    @Inject(method = "onUpdateServer", at = @At("HEAD"))
    private void mekenthalpy$beginBurn(CallbackInfoReturnable<Boolean> callback) {
        mekenthalpy$fuelStats = null;
        mekenthalpy$etheneYield = 0;
        mekenthalpy$creditedEtheneEnergy = -1;
    }

    @WrapOperation(method = "onUpdateServer", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/energy/BasicEnergyContainer;insert(JLmekanism/api/Action;Lmekanism/api/AutomationType;)J"), require = 2)
    private long mekenthalpy$trackEfficientBurn(BasicEnergyContainer buffer, long offered, Action action,
            AutomationType automation, Operation<Long> original) {
        if (action.simulate()) {
            var tile = (TileEntityMekanism) (Object) this;
            if (MachineUpgrades.hasInstalledParts(tile)) {
                mekenthalpy$fuelStats = MachineUpgrades.stats(tile);
                mekenthalpy$etheneYield = mekenthalpy$prepareEtheneYield(tile, mekenthalpy$fuelStats);
            }
            if (mekenthalpy$etheneYield > 0) {
                mekenthalpy$creditedEtheneEnergy = 0;
                return original.call(buffer, mekenthalpy$etheneYield, action, automation);
            }
        }
        long remainder = original.call(buffer, offered, action, automation);
        if (mekenthalpy$etheneYield > 0) {
            mekenthalpy$creditedEtheneEnergy = offered - remainder;
        }
        return remainder;
    }

    @Unique
    private static long mekenthalpy$prepareEtheneYield(TileEntityMekanism tile, MachineUpgrades.Stats stats) {
        ChemicalStack stack = tile.getChemicalTanks(null).getFirst().getStack();
        if (!stack.is(MekanismChemicals.ETHENE.get())) {
            return 0;
        }
        var fuel = mekenthalpy$fuel(stack);
        if (fuel == null) {
            return 0;
        }
        long boosted = stats.efficientGeneratorYield(fuel.energyPerTick());
        return boosted > fuel.energyPerTick() ? boosted : 0;
    }

    @Unique
    @SuppressWarnings("removal")
    private static ChemicalFuel mekenthalpy$fuel(ChemicalStack stack) {
        var fuel = stack.getData(IMekanismDataMapTypes.INSTANCE.chemicalFuel());
        if (fuel != null) {
            return fuel;
        }
        var legacy = stack.getLegacy(ChemicalAttributes.Fuel.class);
        return legacy == null ? null : legacy.asModern();
    }

    @ModifyExpressionValue(method = "getToUse", at = @At(value = "INVOKE", target = "Ljava/lang/Math;ceil(D)D"))
    private double mekenthalpy$increaseBurnBudget(double nativeBudget) {
        return mekenthalpy$fuelStats == null ? nativeBudget : mekenthalpy$fuelStats.gasBurnBudget((long) nativeBudget);
    }

    @ModifyVariable(method = "onUpdateServer", at = @At("STORE"), name = "toUse")
    private long mekenthalpy$capCommittedBurn(long nativeBurn) {
        var stats = mekenthalpy$fuelStats;
        if (stats == null || mekenthalpy$etheneYield == 0 && stats.gasBurnRateMultiplier().compareTo(BigDecimal.ONE) == 0) {
            return nativeBurn;
        }
        long energyPerBurn = mekenthalpy$etheneYield > 0 ? mekenthalpy$etheneYield : generationRate;
        if (energyPerBurn <= 0 || maxBurnTicks <= 0) {
            return 0;
        }
        // MoreMachine scales the proposed burn again after getToUse. Limit the exact amount passed to both debit and credit.
        var tile = (TileEntityMekanism) (Object) this;
        long stored = tile.getChemicalTanks(null).getFirst().getStored();
        long available = MathUtils.addClamped(burnTicks, MathUtils.multiplyClamped(stored, maxBurnTicks));
        long room = MekanismMachineSupport.energy(tile).getNeeded();
        return Math.max(0, Math.min(nativeBurn, Math.min(available, room / energyPerBurn)));
    }

    @ModifyArg(method = "onUpdateServer", at = @At(value = "INVOKE", target = "Lmekanism/api/math/MathUtils;multiplyClamped(JJ)J"), index = 0)
    private long mekenthalpy$applyEtheneYield(long nativeYield) {
        return mekenthalpy$etheneYield > 0 ? mekenthalpy$etheneYield : nativeYield;
    }

    @ModifyReturnValue(method = "getProductionRate", at = @At("RETURN"))
    private long mekenthalpy$reportCreditedPower(long nominal) {
        return mekenthalpy$creditedEtheneEnergy < 0 ? nominal : mekenthalpy$creditedEtheneEnergy;
    }

    @Inject(method = "addContainerTrackers", at = @At("TAIL"))
    private void mekenthalpy$trackCreditedPower(MekanismContainer menu, CallbackInfo callback) {
        menu.track(SyncableLong.create(this::mekenthalpy$lastEfficientGasProduction, value -> mekenthalpy$creditedEtheneEnergy = value));
    }

    @Override
    public long mekenthalpy$lastEfficientGasProduction() {
        return mekenthalpy$creditedEtheneEnergy;
    }
}
