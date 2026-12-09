package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.NativeProcessingExperience;
import dev.mekenthalpy.recipe.NativeSmeltingRecipe;
import java.util.function.BooleanSupplier;
import mekanism.api.recipes.ItemStackToItemStackRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.api.recipes.cache.OneInputCachedRecipe;
import mekanism.api.recipes.inputs.IInputHandler;
import mekanism.api.recipes.outputs.IOutputHandler;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.factory.TileEntityItemStackToItemStackFactory;
import mekanism.common.tile.prefab.TileEntityElectricMachine;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {TileEntityElectricMachine.class, TileEntityItemStackToItemStackFactory.class}, remap = false)
abstract class NativeSmeltingRecipeMixin {
    @WrapOperation(
            method = "createNewCachedRecipe(Lmekanism/api/recipes/ItemStackToItemStackRecipe;I)Lmekanism/api/recipes/cache/CachedRecipe;",
            at = @At(value = "INVOKE",
                    target = "Lmekanism/api/recipes/cache/OneInputCachedRecipe;itemToItem(Lmekanism/api/recipes/ItemStackToItemStackRecipe;Ljava/util/function/BooleanSupplier;Lmekanism/api/recipes/inputs/IInputHandler;Lmekanism/api/recipes/outputs/IOutputHandler;)Lmekanism/api/recipes/cache/OneInputCachedRecipe;")
    )
    private OneInputCachedRecipe<ItemStack, ItemStack, ItemStackToItemStackRecipe> mekenthalpy$creditSmelting(
            ItemStackToItemStackRecipe recipe, BooleanSupplier recheckAllErrors, IInputHandler<ItemStack> input,
            IOutputHandler<ItemStack> output, Operation<OneInputCachedRecipe<ItemStack, ItemStack, ItemStackToItemStackRecipe>> original) {
        if (recipe instanceof NativeSmeltingRecipe smelting) {
            output = NativeProcessingExperience.credit((TileEntityMekanism) (Object) this, smelting.experienceHundredths(), output);
        }
        return original.call(recipe, recheckAllErrors, input, output);
    }

    @Inject(method = "createNewCachedRecipe(Lmekanism/api/recipes/ItemStackToItemStackRecipe;I)Lmekanism/api/recipes/cache/CachedRecipe;",
            at = @At("RETURN"))
    private void mekenthalpy$setSmeltingCost(ItemStackToItemStackRecipe recipe, int index,
                                            CallbackInfoReturnable<CachedRecipe<ItemStackToItemStackRecipe>> result) {
        if (recipe instanceof NativeSmeltingRecipe smelting) {
            var energy = (Object) this instanceof TileEntityElectricMachine machine ? machine.getEnergyContainer()
                    : ((TileEntityItemStackToItemStackFactory) (Object) this).getEnergyContainer();
            int multiplier = smelting.energyMultiplier();
            result.getReturnValue().setEnergyRequirements(
                    () -> Math.min(energy.getEnergyPerTick(), Long.MAX_VALUE / multiplier) * multiplier, energy);
        }
    }
}
