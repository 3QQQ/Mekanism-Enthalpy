package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.integration.mekanism.NativeGenerator;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.capabilities.fluid.BasicFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.jerry.meklg.common.tile.generator.TileEntitySolarHeatGenerator", remap = false)
abstract class SolarHeatGeneratorMixin implements NativeGenerator.Heat, MachineUpgrades.FluidCapacityHost {
    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/BasicFluidTank;input(ILjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/BasicFluidTank;"))
    private BasicFluidTank mekenthalpy$expandWorkingFluidTank(int capacity, Predicate<FluidStack> validator,
            IContentsListener listener, Operation<BasicFluidTank> original) {
        return AugmentableFluidTank.input((TileEntityMekanism) (Object) this, capacity, validator, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;inputModern(JLjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$expandColdCoolant(long capacity, Predicate<ChemicalStack> validator, IContentsListener listener,
            Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity,
                ConstantPredicates.notExternal(), ConstantPredicates.alwaysTrueBi(), validator, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;createModern(JLjava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/chemical/attribute/ChemicalAttributeValidator;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$expandHotCoolant(long capacity, BiPredicate<ChemicalStack, AutomationType> canExtract,
            BiPredicate<ChemicalStack, AutomationType> canInsert, Predicate<ChemicalStack> validator, ChemicalAttributeValidator attributes,
            IContentsListener listener, Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, canExtract, canInsert, validator, attributes, listener);
    }

    @ModifyReturnValue(method = "getEnergyPerHeat", at = @At("RETURN"))
    private double mekenthalpy$improveSolarHeatConversion(double nativeRate) {
        var tile = (TileEntityMekanism) (Object) this;
        if (nativeRate > 0 && nativeRate < 1 && tile.getLevel() instanceof ServerLevel level
                && level.getServer().isSameThread() && !tile.isRemoved() && MachineUpgrades.hasInstalledParts(tile)) {
            // MoreMachine uses this ratio for both the storage precheck and the eventual FE credit.
            double multiplier = MachineUpgrades.stats(tile).generatorEfficiencyMultiplier().doubleValue();
            return Math.min(1, nativeRate * multiplier);
        }
        return nativeRate;
    }

    @Override
    public boolean supportsProcessingFluidCapacity() {
        return true;
    }
}
