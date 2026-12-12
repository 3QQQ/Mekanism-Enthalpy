package dev.mekenthalpy.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mekenthalpy.upgrade.GeneratorCrafting;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ShapelessRecipe.class)
abstract class AdvancedSolarRecyclingMixin {
    @ModifyReturnValue(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"))
    private ItemStack mekenthalpy$keepInstalledSolarParts(ItemStack output, CraftingInput input) {
        return GeneratorCrafting.protectSolarRecycling(input, output);
    }
}
