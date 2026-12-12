package dev.mekenthalpy.mixin;

import dev.mekenthalpy.integration.thermal.MekPartCrafting;
import java.util.Set;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Some generator upgrades use vanilla shaped recipes instead of Mekanism's data-transfer recipe.
@Mixin(value = ShapedRecipe.class, remap = false)
abstract class MekShapedCraftingMixin {
    @Unique private static final Set<String> mekenthalpy$deviceMods = Set.of("mekanism", "mekanismgenerators",
            "mekanism_extras", "evolvedmekanism", "mekmm", "compactmekanismmachines", "compactmekanismmachinesplus");
    @Unique private static final String ASSEMBLE = "(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;";
    @Unique private static final String MATCHES = "(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z";

    @Inject(method = {"matches" + MATCHES, "m_5818_" + MATCHES}, at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$checkParts(CraftingContainer grid, Level level, CallbackInfoReturnable<Boolean> callback) {
        var recipe = (ShapedRecipe) (Object) this;
        if (callback.getReturnValueZ() && mekenthalpy$deviceMods.contains(recipe.getId().getNamespace())
                && MekPartCrafting.hasParts(grid)
                && MekPartCrafting.transfer(grid, recipe.getResultItem(level.registryAccess()).copy()).isEmpty()) {
            callback.setReturnValue(false);
        }
    }

    @Inject(method = {"assemble" + ASSEMBLE, "m_5874_" + ASSEMBLE}, at = @At("RETURN"), cancellable = true)
    private void mekenthalpy$carryParts(CraftingContainer grid, RegistryAccess registries, CallbackInfoReturnable<ItemStack> callback) {
        var recipe = (ShapedRecipe) (Object) this;
        if (mekenthalpy$deviceMods.contains(recipe.getId().getNamespace())
                && MekPartCrafting.transfer(grid, callback.getReturnValue()).isEmpty()) {
            callback.setReturnValue(ItemStack.EMPTY);
        }
    }
}
