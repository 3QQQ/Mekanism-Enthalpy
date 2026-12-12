package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import dev.mekenthalpy.integration.mekanism.AugmentableFluidTank;
import dev.mekenthalpy.upgrade.MachineUpgrades;
import java.util.function.BiPredicate;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.capabilities.fluid.VariableCapacityFluidTank;
import mekanism.common.tile.base.TileEntityMekanism;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "com.CompactMekanismMachines.common.tile.TileEntityCompactFissionReactor", remap = false)
abstract class CompactFissionCoolantMixin implements MachineUpgrades.ReactorCoolantHost {
    @Shadow public IExtendedFluidTank coolantFluidTank;

    @WrapOperation(method = "getInitialFluidTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;create(Ljava/util/function/IntSupplier;Ljava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/common/capabilities/fluid/VariableCapacityFluidTank;"))
    private VariableCapacityFluidTank mekenthalpy$expandWater(IntSupplier capacity, BiPredicate<FluidStack, AutomationType> canExtract,
            BiPredicate<FluidStack, AutomationType> canInsert, Predicate<FluidStack> validator, IContentsListener listener,
            Operation<VariableCapacityFluidTank> original) {
        return new AugmentableFluidTank((TileEntityMekanism) (Object) this, capacity, canExtract, canInsert, validator, listener);
    }

    // The first and third create calls build the fuel and radioactive waste tanks.
    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lmekanism/common/capabilities/chemical/VariableCapacityChemicalTank;create(Ljava/util/function/LongSupplier;Ljava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/chemical/attribute/ChemicalAttributeValidator;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"))
    private IChemicalTank mekenthalpy$expandColdCoolant(LongSupplier capacity, BiPredicate<ChemicalStack, AutomationType> canExtract,
            BiPredicate<ChemicalStack, AutomationType> canInsert, Predicate<ChemicalStack> validator, ChemicalAttributeValidator attributes,
            IContentsListener listener, Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, canExtract, canInsert, validator, attributes, listener);
    }

    @Override
    public boolean supportsProcessingFluidCapacity() {
        return coolantFluidTank instanceof AugmentableFluidTank tank && tank.nativeCapacity() < Integer.MAX_VALUE;
    }
}
