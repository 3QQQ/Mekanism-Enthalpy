package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekCarriedParts;
import dev.mekenthalpy.integration.thermal.MekComponentHost;
import dev.mekenthalpy.integration.thermal.MekPartCrafting;
import mekanism.common.recipe.upgrade.ItemRecipeData;
import mekanism.common.recipe.upgrade.MekanismShapedRecipe;
import mekanism.common.recipe.upgrade.RecipeUpgradeData;
import mekanism.common.recipe.upgrade.RecipeUpgradeType;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MekanismShapedRecipe.class, remap = false)
abstract class MekPartCraftingMixin {
    @Unique private static final String ASSEMBLE = "(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;";

    @Inject(method = "assemble" + ASSEMBLE, at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$carryInstalledParts(CraftingContainer input, RegistryAccess registries, CallbackInfoReturnable<ItemStack> callback) {
        var original = callback.getReturnValue();
        var result = MekPartCrafting.transfer(input, original, true);
        if (result != original) {
            callback.setReturnValue(result);
        }
    }

    // Prime the copied result before MEK examines its capabilities. Leave the type lookup to MEK and Evolved.
    @ModifyVariable(method = "assemble" + ASSEMBLE, at = @At(value = "STORE", ordinal = 0), ordinal = 1, allow = 1)
    private ItemStack mekenthalpy$prepareStorage(ItemStack output, CraftingContainer grid, RegistryAccess registries) {
        MekPartCrafting.prepareStorage(grid, output);
        return output;
    }

    // Reading the lock creates a live BinMekanismInventory, which can rewrite the donor's slot tag.
    @ModifyArg(method = "assemble" + ASSEMBLE, at = @At(value = "INVOKE",
            target = "Lmekanism/common/recipe/upgrade/RecipeUpgradeData;getUpgradeData(Lmekanism/common/recipe/upgrade/RecipeUpgradeType;Lnet/minecraft/world/item/ItemStack;)Lmekanism/common/recipe/upgrade/RecipeUpgradeData;"), index = 1)
    private ItemStack mekenthalpy$readLockOnCopy(RecipeUpgradeType type, ItemStack input) {
        return type == RecipeUpgradeType.LOCK && MekCarriedParts.equippedStorage(input) == MekComponentHost.BIN ? input.copy() : input;
    }

    @Redirect(method = "assemble" + ASSEMBLE, at = @At(value = "INVOKE",
            target = "Lmekanism/common/recipe/upgrade/RecipeUpgradeData;applyToStack(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean mekenthalpy$transferLargeBins(RecipeUpgradeData<?> data, ItemStack output,
            CraftingContainer input, RegistryAccess registries) {
        if (data instanceof ItemRecipeData && MekPartCrafting.transferExtraBin(input, output)) {
            return true;
        }
        return data.applyToStack(output);
    }
}
