package dev.mekenthalpy.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.AugmentableChemicalTank;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.chemical.attribute.ChemicalAttributeValidator;
import mekanism.api.functions.ConstantPredicates;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = {"com.kaliumstudios.mekanismcustommachines.impl.tile.GenericAdvancedElectricMachineTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericItemToChemicalTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToItemTile",
        "com.kaliumstudios.mekanismcustommachines.impl.tile.GenericChemicalToChemicalTile",
        "com.jerry.mekmm.common.tile.machine.TileEntityReplicator", "com.jerry.mekmm.common.tile.machine.TileEntityChemicalReplicator",
        "com.jerry.mekmm.common.tile.machine.TileEntityFluidReplicator"}, remap = false)
abstract class AddonChemicalTankMixin {
    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;createModern(JLjava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"), require = 0)
    private IChemicalTank mekenthalpy$customTank(long capacity, BiPredicate<ChemicalStack, AutomationType> extract,
            BiPredicate<ChemicalStack, AutomationType> insert, Predicate<ChemicalStack> validator, IContentsListener listener,
            Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, extract, insert, validator, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;createModern(JLjava/util/function/BiPredicate;Ljava/util/function/BiPredicate;Ljava/util/function/Predicate;Lmekanism/api/chemical/attribute/ChemicalAttributeValidator;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"), require = 0)
    private IChemicalTank mekenthalpy$customAttributeTank(long capacity, BiPredicate<ChemicalStack, AutomationType> extract,
            BiPredicate<ChemicalStack, AutomationType> insert, Predicate<ChemicalStack> validator, ChemicalAttributeValidator attributes,
            IContentsListener listener, Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, extract, insert, validator, attributes, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;inputModern(JLjava/util/function/Predicate;Lmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"), require = 0)
    private IChemicalTank mekenthalpy$customInput(long capacity, Predicate<ChemicalStack> validator, IContentsListener listener,
            Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, ConstantPredicates.notExternal(),
                ConstantPredicates.alwaysTrueBi(), validator, listener);
    }

    @WrapOperation(method = "getInitialChemicalTanks", at = @At(value = "INVOKE",
            target = "Lmekanism/api/chemical/BasicChemicalTank;output(JLmekanism/api/IContentsListener;)Lmekanism/api/chemical/IChemicalTank;"), require = 0)
    private IChemicalTank mekenthalpy$customOutput(long capacity, IContentsListener listener, Operation<IChemicalTank> original) {
        return new AugmentableChemicalTank((TileEntityMekanism) (Object) this, capacity, ConstantPredicates.alwaysTrueBi(),
                ConstantPredicates.internalOnly(), ConstantPredicates.alwaysTrue(), listener);
    }
}
