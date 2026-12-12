package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.FactoryThermalAugments;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;

@Pseudo
@Mixin(targets = "cofh.thermal.lib.util.recipes.internal.BaseMachineRecipe", remap = false)
abstract class ThermalRecipeChanceMixin implements FactoryThermalAugments.OutputRules {
    @Shadow @Final protected List<Float> outputItemChances;

    @Override
    public boolean mekenthalpy$canSort(int index) {
        // CoFH represents a locked chance with a negative sign before modifiers are applied.
        return index >= 0 && index < outputItemChances.size() && outputItemChances.get(index) > 0;
    }
}
