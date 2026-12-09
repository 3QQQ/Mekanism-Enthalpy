package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mekenthalpy.integration.mekanism.NativeSealableSlot;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// The item-stack overload of Mekanism's InputHelper creates this recipe input view.
@Mixin(targets = "mekanism.api.recipes.inputs.InputHelper$1", remap = false)
abstract class NativeSealRecipeInputMixin {
    @WrapOperation(method = "getInput()Lnet/minecraft/world/item/ItemStack;", at = @At(value = "INVOKE",
            target = "Lmekanism/api/inventory/IInventorySlot;getStack()Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack mekenthalpy$hideSealFromRecipe(IInventorySlot slot, Operation<ItemStack> original) {
        var input = original.call(slot);
        return NativeSealableSlot.sealed(slot, input) ? ItemStack.EMPTY : input;
    }
}
